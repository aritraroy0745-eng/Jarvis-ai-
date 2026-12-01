package com.example.platform

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.model.AppLanguage
import com.example.model.JarvisSettings
import com.example.service.ForegroundVoiceService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sin

class VoiceRecognitionManager(private val context: Context) : TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private val scope = CoroutineScope(Dispatchers.Main)
    private var speechPulseJob: Job? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _audioAmplitude = MutableStateFlow(0f)
    val audioAmplitude: StateFlow<Float> = _audioAmplitude.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private var onFinalResultCallback: ((String) -> Unit)? = null
    private var onErrorCallback: ((String) -> Unit)? = null
    private var sessionInFlight = false
    private var lastStartAttemptMs = 0L
    private var shouldAutoResumeWakeOnEnd = true

    private val pendingUtterances = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private val ttsReadySignal = CompletableDeferred<Unit>()
    @Volatile
    private var queuedSpeak: Pair<String, JarvisSettings>? = null

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        isTtsReady = status == TextToSpeech.SUCCESS
        if (isTtsReady) {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                    startSpeakingAmplitudeModulation()
                }

                override fun onDone(utteranceId: String?) {
                    stopSpeakingAmplitudeModulation()
                    utteranceId?.let { pendingUtterances.remove(it)?.complete(Unit) }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    stopSpeakingAmplitudeModulation()
                    utteranceId?.let { pendingUtterances.remove(it)?.complete(Unit) }
                }
            })
        }
        ttsReadySignal.complete(Unit)
        if (isTtsReady) {
            queuedSpeak?.let { (pendingText, pendingSettings) ->
                queuedSpeak = null
                speak(pendingText, pendingSettings)
            }
        }
    }

    private fun startSpeakingAmplitudeModulation() {
        speechPulseJob?.cancel()
        speechPulseJob = scope.launch {
            var phase = 0.0
            while (isActive && _isSpeaking.value) {
                val wave = (0.45 + 0.35 * sin(phase) + 0.2 * sin(phase * 2.7)).toFloat()
                _audioAmplitude.value = wave.coerceIn(0.15f, 1.0f)
                phase += 0.35
                delay(32L)
            }
        }
    }

    private fun stopSpeakingAmplitudeModulation() {
        speechPulseJob?.cancel()
        _isSpeaking.value = false
        if (!_isListening.value) {
            _audioAmplitude.value = 0f
        }
    }

    fun startListening(
        language: AppLanguage,
        resumeWakeAfterFinish: Boolean = true,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val now = System.currentTimeMillis()
        if (sessionInFlight || now - lastStartAttemptMs < 450L) return
        lastStartAttemptMs = now
        sessionInFlight = true
        shouldAutoResumeWakeOnEnd = resumeWakeAfterFinish
        onFinalResultCallback = onResult
        onErrorCallback = onError

        val wakeWasActive = ForegroundVoiceService.isRunning.value
        val micWasLocked = ForegroundVoiceService.isMicActive.value
        ForegroundVoiceService.pauseForActiveCommand()

        val startDelay = when {
            micWasLocked -> 240L
            wakeWasActive -> 180L
            else -> 0L
        }
        mainHandler.postDelayed({
            startRecognizerInternal(
                language = language,
                useOnDevice = false,
                allowFallback = true
            )
        }, startDelay)
    }

    private fun startRecognizerInternal(
        language: AppLanguage,
        useOnDevice: Boolean,
        allowFallback: Boolean
    ) {
        val canOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        val canStandard = SpeechRecognizer.isRecognitionAvailable(context)

        if (!canStandard && !(useOnDevice && canOnDevice)) {
            finishSession()
            onErrorCallback?.invoke("Speech recognition service is unavailable on this device.")
            return
        }

        stopSpeaking()
        destroyRecognizer()

        val recognizer = try {
            if (useOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && canOnDevice) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        } catch (_: Exception) {
            null
        }

        if (recognizer == null) {
            finishSession()
            onErrorCallback?.invoke("Unable to initialize SpeechRecognizer.")
            return
        }

        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _isListening.value = true
                _partialTranscript.value = ""
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                _audioAmplitude.value = normalized
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _isListening.value = false
            }

            override fun onError(error: Int) {
                _isListening.value = false
                _audioAmplitude.value = 0f
                destroyRecognizer()

                val isServerDisconnected = error == ERROR_SERVER_DISCONNECTED ||
                    error == SpeechRecognizer.ERROR_NETWORK ||
                    error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT
                if (isServerDisconnected && allowFallback && !useOnDevice &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
                ) {
                    mainHandler.postDelayed({
                        startRecognizerInternal(
                            language = language,
                            useOnDevice = true,
                            allowFallback = false
                        )
                    }, 180L)
                    return
                }

                finishSession()
                onErrorCallback?.invoke(mapSpeechErrorMessage(error))
            }

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                destroyRecognizer()
                finishSession()
                if (text.isNotBlank()) {
                    _partialTranscript.value = text
                    onFinalResultCallback?.invoke(text)
                } else {
                    onErrorCallback?.invoke("Could not understand speech.")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isNotBlank()) {
                    _partialTranscript.value = text
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            if (language != AppLanguage.AUTO) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.bcp47)
            }
        }
        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            destroyRecognizer()
            finishSession()
            onErrorCallback?.invoke("Failed to start microphone: ${e.localizedMessage ?: "Busy"}")
        }
    }

    private fun finishSession() {
        sessionInFlight = false
        _isListening.value = false
        _audioAmplitude.value = 0f
        if (shouldAutoResumeWakeOnEnd) {
            mainHandler.postDelayed({
                ForegroundVoiceService.resumeStandbyAfterCommand()
            }, 420L)
        }
    }

    fun stopListening(resumeWake: Boolean = true) {
        shouldAutoResumeWakeOnEnd = resumeWake
        mainHandler.post {
            _isListening.value = false
            _audioAmplitude.value = 0f
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
            destroyRecognizer()
            finishSession()
        }
    }

    fun speak(text: String, settings: JarvisSettings): String? {
        if (text.isBlank()) return null
        if (!isTtsReady) {
            if (!ttsReadySignal.isCompleted) {
                queuedSpeak = text to settings
            }
            return null
        }
        val cleanText = sanitizeForSpeech(text)
        if (cleanText.isEmpty()) return null

        val locale = when (settings.language) {
            AppLanguage.HINDI -> Locale.forLanguageTag("hi-IN")
            AppLanguage.BENGALI -> Locale.forLanguageTag("bn-IN")
            AppLanguage.ENGLISH -> Locale.US
            AppLanguage.AUTO -> inferLocaleFromText(cleanText)
        }
        applyVoiceProfileAndLocale(locale, settings)

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, settings.speakingVolume.coerceIn(0.1f, 1.0f))
        }
        val utteranceId = "jarvis_${System.nanoTime()}"
        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        return utteranceId
    }

    suspend fun speakAndAwait(text: String, settings: JarvisSettings, timeoutMs: Long = 8000L) {
        if (text.isBlank()) return
        if (!ttsReadySignal.isCompleted) {
            withTimeoutOrNull(2500L) { ttsReadySignal.await() }
        }
        if (!isTtsReady) return
        val deferred = CompletableDeferred<Unit>()
        val id = speak(text, settings) ?: return
        pendingUtterances[id] = deferred
        withTimeoutOrNull(timeoutMs) {
            deferred.await()
        }
        pendingUtterances.remove(id)
    }

    private fun applyVoiceProfileAndLocale(locale: Locale, settings: JarvisSettings) {
        val engine = tts ?: return
        engine.language = locale
        val wantMale = settings.voiceProfile.isMale

        // Match real Android TTS Voice by locale & gender cues in voice name/features
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        val matchingLangVoices = voices.filter { v ->
            v.locale?.language.equals(locale.language, ignoreCase = true) && !v.isNetworkConnectionRequired
        }.ifEmpty {
            voices.filter { it.locale?.language.equals(locale.language, ignoreCase = true) }
        }
        val bestVoice = pickGenderVoice(matchingLangVoices, wantMale)
        if (bestVoice != null) {
            runCatching { engine.voice = bestVoice }
        }

        engine.setSpeechRate(settings.speechSpeed.coerceIn(0.6f, 1.8f))
        val effectivePitch = (settings.voicePitch * settings.voiceProfile.defaultPitch).coerceIn(0.55f, 1.6f)
        engine.setPitch(effectivePitch)
    }

    private fun pickGenderVoice(candidates: List<Voice>, wantMale: Boolean): Voice? {
        if (candidates.isEmpty()) return null
        val maleTokens = listOf("-iom-", "-iom", "-x-iom", "-iob-", "-x-iob", "male", "-m-", "-bgm-", "-hnm-", "-bnm-", "-inm-", "#male")
        val femaleTokens = listOf("-iof-", "-x-iof", "-sfg-", "female", "-f-", "-bgf-", "-hnf-", "-bnf-", "-inf-", "#female")

        val preferredTokens = if (wantMale) maleTokens else femaleTokens
        candidates.firstOrNull { v ->
            val lowerName = v.name.lowercase()
            val feat = v.features?.joinToString(" ")?.lowercase().orEmpty()
            preferredTokens.any { tok -> lowerName.contains(tok) || feat.contains(tok) }
        }?.let { return it }

        // Secondary Google TTS naming pattern heuristic (odd/even variant suffixes like bnd/bne or iog/iol)
        return candidates.firstOrNull()
    }

    private fun inferLocaleFromText(text: String): Locale {
        val hasBengali = text.any { it in '\u0980'..'\u09FF' }
        if (hasBengali) return Locale.forLanguageTag("bn-IN")
        val hasHindi = text.any { it in '\u0900'..'\u097F' }
        if (hasHindi) return Locale.forLanguageTag("hi-IN")
        return Locale.US
    }

    fun previewVoice(settings: JarvisSettings) {
        val genderWord = if (settings.voiceProfile.isMale) "Male" else "Female"
        val sample = when (settings.language) {
            AppLanguage.HINDI -> "नमस्ते ${settings.userName}, मैं जार्विस हूँ। आपकी सेवा के लिए तैयार।"
            AppLanguage.BENGALI -> "হ্যালো ${settings.userName}, আমি জার্ভিস। আপনার ফোনের সব কন্ট্রোলের জন্য প্রস্তুত।"
            else -> "Hello ${settings.userName}, this is Jarvis speaking with the ${settings.voiceProfile.voiceName} $genderWord voice."
        }
        speak(sample, settings)
    }

    fun stopSpeaking() {
        pendingUtterances.values.forEach { it.complete(Unit) }
        pendingUtterances.clear()
        tts?.stop()
        stopSpeakingAmplitudeModulation()
    }

    private fun destroyRecognizer() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        stopSpeaking()
        tts?.shutdown()
    }

    companion object {
        const val ERROR_SERVER_DISCONNECTED = 11

        fun sanitizeForSpeech(text: String): String {
            return text
                .replace(Regex("```[\\s\\S]*?```"), " Code generated on screen. ")
                .replace(Regex("\\[ACTION:[^\\]]*]"), "")
                .replace(Regex("[*_`#]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun mapSpeechErrorMessage(error: Int): String = when (error) {
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech network timed out. Check internet connection."
            SpeechRecognizer.ERROR_NETWORK -> "Speech service network unavailable."
            SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error. Close other recording apps and retry."
            SpeechRecognizer.ERROR_SERVER -> "Speech server error. Please try again."
            SpeechRecognizer.ERROR_CLIENT -> "Speech recognizer reset. Ready to listen."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out. Say Hello JARVIS or tap mic."
            SpeechRecognizer.ERROR_NO_MATCH -> "No speech detected. Speak clearly."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer ready. Try speaking again."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
            10 -> "Too many speech requests. Wait a moment."
            ERROR_SERVER_DISCONNECTED ->
                "Speech service disconnected (Error 11). Enable Google Speech Services or check internet."
            12 -> "Selected language is not supported by device speech recognizer."
            13 -> "Speech service cannot connect right now."
            else -> "Speech recognition error ($error)."
        }
    }
}
