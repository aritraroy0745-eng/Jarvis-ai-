package com.example.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.ai.GeminiApiRepository
import com.example.model.AiProvider
import com.example.security.SecurityManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Single-session continuous AudioRecord wake-word engine for "HELLO JARVIS".
 * Fixes blank-transcript pipe bug, supports Press-and-Hold enrollment,
 * and falls back cleanly across DTW voiceprint, Android 13+ on-device pipe,
 * Gemini Flash Lite audio spotter, and Groq/OpenAI Whisper transcription.
 */
class WakeWordEngine(
    private val context: Context,
    private val onWakeDetected: () -> Unit,
    private val onMicStateChanged: (Boolean) -> Unit,
    private val onStatusError: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val vad = AdaptiveVadGate(sampleRate = SAMPLE_RATE)
    private val voiceprintStore = VoiceprintStore(File(context.filesDir, "jarvis_wake_voiceprint.json"))

    private val isVerifying = AtomicBoolean(false)
    @Volatile private var shouldRun = false
    @Volatile private var isPaused = false
    @Volatile private var wakeLockoutUntilMs = 0L
    @Volatile private var activeAudioRecord: AudioRecord? = null
    private var captureJob: Job? = null

    private val aiVerifier by lazy {
        val security = SecurityManager(context)
        GeminiApiRepository(
            storedKeyProvider = { security.readProviderKey(AiProvider.GEMINI) },
            providerKeyLookup = { p -> security.readProviderKey(p) }
        )
    }

    fun start() {
        if (shouldRun) return
        shouldRun = true
        isPaused = false
        launchCaptureLoopIfNeeded()
    }

    fun pauseForCommand() {
        isPaused = true
        stopCaptureLoopOnly()
        onMicStateChanged(false)
    }

    fun resumeAfterCommand() {
        if (!shouldRun) return
        isPaused = false
        wakeLockoutUntilMs = System.currentTimeMillis() + 1200L
        vad.reset()
        launchCaptureLoopIfNeeded()
    }

    fun stop() {
        shouldRun = false
        isPaused = false
        stopCaptureLoopOnly()
        onMicStateChanged(false)
    }

    fun destroy() {
        stop()
        scope.cancel()
    }

    private fun launchCaptureLoopIfNeeded() {
        if (!shouldRun || isPaused || captureJob?.isActive == true) return
        captureJob = scope.launch {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                onMicStateChanged(false)
                onStatusError("Microphone permission is required for Hello JARVIS.")
                shouldRun = false
                return@launch
            }

            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) {
                onMicStateChanged(false)
                onStatusError("Audio hardware unavailable for wake-word capture.")
                shouldRun = false
                return@launch
            }

            var recorder: AudioRecord? = null
            for (attempt in 0 until 3) {
                val candidate = createRecorder(maxOf(minBuf * 2, FRAME_SAMPLES * 4))
                if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                    recorder = candidate
                    break
                }
                candidate?.release()
                if (!shouldRun || isPaused || !isActive) return@launch
                delay(750L)
            }
            if (recorder == null) {
                onMicStateChanged(false)
                onStatusError("Unable to initialize microphone (may be in use by another app).")
                shouldRun = false
                return@launch
            }

            activeAudioRecord = recorder
            vad.reset()
            val frame = ShortArray(FRAME_SAMPLES)
            var consecutiveReadErrors = 0

            try {
                recorder.startRecording()
                onMicStateChanged(true)

                while (isActive && shouldRun && !isPaused) {
                    val audioMgr = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    val inCall = audioMgr?.mode == AudioManager.MODE_IN_CALL ||
                        audioMgr?.mode == AudioManager.MODE_IN_COMMUNICATION
                    if (inCall) {
                        onMicStateChanged(false)
                        delay(600L)
                        continue
                    }

                    val read = recorder.read(frame, 0, frame.size)
                    if (read < 0) {
                        consecutiveReadErrors++
                        if (consecutiveReadErrors >= 4) {
                            onStatusError("Microphone stream interrupted; wake standby paused cleanly.")
                            shouldRun = false
                            break
                        }
                        delay(150L)
                        continue
                    }
                    consecutiveReadErrors = 0

                    val now = System.currentTimeMillis()
                    if (now < wakeLockoutUntilMs || isVerifying.get()) {
                        continue
                    }

                    val utterance = vad.feed(frame, read) ?: continue
                    if (isVerifying.compareAndSet(false, true)) {
                        scope.launch {
                            try {
                                val matched = verifyUtterance(utterance)
                                if (matched && shouldRun && !isPaused) {
                                    val triggerNow = System.currentTimeMillis()
                                    if (triggerNow >= wakeLockoutUntilMs) {
                                        wakeLockoutUntilMs = triggerNow + WAKE_COOLDOWN_MS
                                        pauseForCommand()
                                        mainHandler.post { onWakeDetected() }
                                    }
                                }
                            } finally {
                                isVerifying.set(false)
                            }
                        }
                    }
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Mic permission revoked while running", e)
                onStatusError("Microphone access revoked.")
                shouldRun = false
            } catch (e: Exception) {
                Log.e(TAG, "Wake-word loop error", e)
                onStatusError("Wake-word audio error: ${e.localizedMessage ?: "Unknown"}")
            } finally {
                onMicStateChanged(false)
                releaseRecorder(recorder)
                if (activeAudioRecord === recorder) activeAudioRecord = null
            }
        }
    }

    private suspend fun verifyUtterance(samples: ShortArray): Boolean {
        // 1. Offline user-enrolled voiceprint matcher (fastest, works in any accent/language)
        if (voiceprintStore.hasEnrolledTemplates() && voiceprintStore.matches(samples)) {
            return true
        }

        // 2. Android 13+ silent on-device SpeechRecognizer via EXTRA_AUDIO_SOURCE pipe (no mic open)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
            val transcript = transcribeViaOnDeviceAudioPipe(samples)
            if (!transcript.isNullOrBlank()) {
                if (WakePhraseMatcher.isHelloJarvisPhrase(transcript)) return true
                // Only reject offline immediately when no online AI audio spotter key is configured;
                // accented/multilingual "Hello JARVIS" utterances fall through to Gemini/Whisper verification.
                if (!aiVerifier.hasActiveApiKey()) return false
            }
        }

        // 3. Always-online AI audio spotter (Gemini Flash Lite or Groq/OpenAI Whisper)
        if (aiVerifier.hasActiveApiKey()) {
            val wav = WakePhraseMatcher.pcm16ToWav(samples, SAMPLE_RATE)
            val aiMatch = aiVerifier.verifyWakePhraseAudio(wav)
            if (aiMatch != null) return aiMatch
        }

        return false
    }

    private suspend fun transcribeViaOnDeviceAudioPipe(samples: ShortArray): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val deferred = CompletableDeferred<String?>()
        val pipe = runCatching { ParcelFileDescriptor.createPipe() }.getOrNull() ?: return null
        val readFd = pipe[0]
        val writeFd = pipe[1]

        scope.launch {
            runCatching {
                ParcelFileDescriptor.AutoCloseOutputStream(writeFd).use { out ->
                    val bytes = ByteArray(samples.size * 2)
                    for (i in samples.indices) {
                        val s = samples[i].toInt()
                        bytes[i * 2] = (s and 0xFF).toByte()
                        bytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                    }
                    out.write(bytes)
                    out.flush()
                }
            }
        }

        mainHandler.post {
            var sr: SpeechRecognizer? = null
            try {
                sr = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                sr.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) {
                        sr?.destroy()
                        runCatching { readFd.close() }
                        deferred.complete(null)
                    }
                    override fun onResults(results: Bundle?) {
                        val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        val joined = list.joinToString(" | ")
                        sr?.destroy()
                        runCatching { readFd.close() }
                        deferred.complete(joined)
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readFd)
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, SAMPLE_RATE)
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                }
                sr.startListening(intent)
            } catch (_: Exception) {
                sr?.destroy()
                runCatching { readFd.close() }
                deferred.complete(null)
            }
        }

        return withTimeoutOrNull(3000L) { deferred.await() }
    }

    private fun createRecorder(bufferSize: Int): AudioRecord? {
        val sources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )
        for (src in sources) {
            val rec = runCatching {
                AudioRecord(
                    src,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            }.getOrNull()
            if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) return rec
            rec?.release()
        }
        return null
    }

    private fun stopCaptureLoopOnly() {
        captureJob?.cancel()
        captureJob = null
        activeAudioRecord?.let { releaseRecorder(it) }
        activeAudioRecord = null
    }

    private fun releaseRecorder(recorder: AudioRecord) {
        runCatching {
            if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                recorder.stop()
            }
        }
        runCatching { recorder.release() }
    }

    /**
     * Press-and-Hold continuous voice recorder for user-controlled "Hello JARVIS" voiceprint capture.
     */
    class HoldEnrollmentRecorder(private val context: Context) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val buffer = mutableListOf<Short>()
        @Volatile private var recording = false
        private var recordJob: Job? = null

        fun start(): Boolean {
            if (recording) return false
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) return false
            recording = true
            buffer.clear()
            recordJob = scope.launch {
                val minBuf = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)
                val recorder = runCatching {
                    AudioRecord(
                        MediaRecorder.AudioSource.VOICE_RECOGNITION,
                        SAMPLE_RATE,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBuf * 2
                    )
                }.getOrNull() ?: run {
                    recording = false
                    return@launch
                }
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    recorder.release()
                    recording = false
                    return@launch
                }
                val chunk = ShortArray(480)
                val maxSamples = SAMPLE_RATE * 5 // safety cap at 5 seconds
                try {
                    recorder.startRecording()
                    while (isActive && recording && buffer.size < maxSamples) {
                        val read = recorder.read(chunk, 0, chunk.size)
                        if (read <= 0) break
                        synchronized(buffer) {
                            for (i in 0 until read) buffer.add(chunk[i])
                        }
                    }
                } finally {
                    runCatching { recorder.stop() }
                    runCatching { recorder.release() }
                }
            }
            return true
        }

        suspend fun stopAndSave(): Result<Int> = kotlinx.coroutines.withContext(Dispatchers.IO) {
            recording = false
            recordJob?.join()
            val samples = synchronized(buffer) { buffer.toShortArray() }
            if (samples.size < SAMPLE_RATE / 3) {
                return@withContext Result.failure(
                    IllegalStateException("Hold button longer while saying \"Hello JARVIS\".")
                )
            }
            val trimmed = trimSilence(samples)
            if (trimmed.size < SAMPLE_RATE / 4) {
                return@withContext Result.failure(
                    IllegalStateException("No clear voice captured. Hold & speak \"Hello JARVIS\" clearly.")
                )
            }
            val store = VoiceprintStore(File(context.filesDir, "jarvis_wake_voiceprint.json"))
            val count = store.addTemplateFromPcm(trimmed)
            Result.success(count)
        }

        fun cancel() {
            recording = false
            recordJob?.cancel()
            scope.cancel()
        }
    }

    companion object {
        private const val TAG = "JarvisWakeWordEngine"
        const val SAMPLE_RATE = 16_000
        private const val FRAME_SAMPLES = 480
        private const val WAKE_COOLDOWN_MS = 4500L

        private fun trimSilence(samples: ShortArray): ShortArray {
            val (rms, _) = WakePhraseMatcher.computeRmsAndZcr(samples, samples.size)
            val gate = maxOf(200f, rms * 0.35f)
            var start = 0
            var end = samples.lastIndex
            while (start < samples.size && kotlin.math.abs(samples[start].toFloat()) < gate) start++
            while (end > start && kotlin.math.abs(samples[end].toFloat()) < gate) end--
            val s = (start - 800).coerceAtLeast(0)
            val e = (end + 800).coerceAtMost(samples.lastIndex)
            return if (e > s) samples.copyOfRange(s, e + 1) else samples
        }
    }
}
