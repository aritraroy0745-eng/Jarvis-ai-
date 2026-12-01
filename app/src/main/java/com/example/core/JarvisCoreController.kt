package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.ai.AiRepository
import com.example.ai.ConnectionCheckResult
import com.example.ai.GeminiApiRepository
import com.example.data.local.JarvisDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.repository.JarvisRepository
import com.example.model.ActionConfirmation
import com.example.model.AiProvider
import com.example.model.AppLanguage
import com.example.model.ChatMessage
import com.example.model.DeviceTelemetry
import com.example.model.JarvisSettings
import com.example.model.OrbState
import com.example.model.PermissionStatusItem
import com.example.model.SimOption
import com.example.model.WeatherInfo
import com.example.model.WebsiteProject
import com.example.platform.AppLauncherManager
import com.example.platform.CommandResult
import com.example.platform.CommandRouter
import com.example.platform.ContactManager
import com.example.platform.ContactMatch
import com.example.platform.InstalledAppInfo
import com.example.platform.PermissionManager
import com.example.platform.PhoneControlManager
import com.example.platform.ReminderWorker
import com.example.platform.TelemetryManager
import com.example.platform.VoiceRecognitionManager
import com.example.platform.WeatherService
import com.example.security.SecurityManager
import com.example.service.FloatingOrbService
import com.example.service.ForegroundVoiceService
import com.example.service.JarvisNotificationListenerService
import com.example.service.ScreenShareService
import com.example.service.VoiceprintStore
import com.example.service.WakeWordEngine
import com.example.service.WakeWordManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/**
 * Process-wide singleton core orchestrator so JARVIS voice wake, commands, AI chat,
 * TTS, and phone actions operate both INSIDE MainActivity and OUTSIDE the app via
 * ForegroundVoiceService and FloatingOrbService.
 */
class JarvisCoreController private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val db = JarvisDatabase.getInstance(appContext)
    val settingsStore = SettingsDataStore(appContext)
    val securityManager = SecurityManager(appContext)
    val repository = JarvisRepository(db, settingsStore, securityManager)

    val aiRepository: AiRepository = GeminiApiRepository(
        storedKeyProvider = { repository.readApiConfigSecret() },
        providerKeyLookup = { p -> repository.readProviderKey(p) }
    )
    private val voiceprintStore = VoiceprintStore(File(appContext.filesDir, "jarvis_wake_voiceprint.json"))

    val permissionManager = PermissionManager(appContext)
    val telemetryManager = TelemetryManager(appContext)
    val contactManager = ContactManager(appContext)
    val appLauncher = AppLauncherManager(appContext)
    val phoneControl = PhoneControlManager(appContext)
    val voiceManager = VoiceRecognitionManager(appContext)
    val wakeWordManager = WakeWordManager(appContext, permissionManager)
    val weatherService = WeatherService()
    private val commandRouter = CommandRouter(appLauncher, phoneControl, contactManager, telemetryManager)

    val settings: StateFlow<JarvisSettings> = repository.settings.stateIn(
        scope, SharingStarted.Eagerly, JarvisSettings()
    )
    val chatMessages = repository.chatMessages.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())
    val memories = repository.memories.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())
    val reminders = repository.reminders.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())
    val notes = repository.notes.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())
    val websiteProjects = repository.websiteProjects.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())
    val customCommands = repository.customCommands.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())
    val notificationLogs = repository.notificationLogs.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _telemetry = MutableStateFlow(telemetryManager.collectTelemetry())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _permissions = MutableStateFlow(permissionManager.getAllPermissionStatuses())
    val permissions: StateFlow<List<PermissionStatusItem>> = _permissions.asStateFlow()

    private val _simOptions = MutableStateFlow(telemetryManager.getSupportedSimOptions())
    val simOptions: StateFlow<List<SimOption>> = _simOptions.asStateFlow()

    private val _hasGeminiApiKey = MutableStateFlow(aiRepository.hasActiveApiKey())
    val hasGeminiApiKey: StateFlow<Boolean> = _hasGeminiApiKey.asStateFlow()

    private val _configuredProviders = MutableStateFlow(repository.configuredProviders())
    val configuredProviders: StateFlow<List<AiProvider>> = _configuredProviders.asStateFlow()

    private val _wakeVoiceprintCount = MutableStateFlow(voiceprintStore.templateCount())
    val wakeVoiceprintCount: StateFlow<Int> = _wakeVoiceprintCount.asStateFlow()

    private val _isEnrollingVoiceprint = MutableStateFlow(false)
    val isEnrollingVoiceprint: StateFlow<Boolean> = _isEnrollingVoiceprint.asStateFlow()

    private val _activeRoute = MutableStateFlow("home")
    val activeRoute: StateFlow<String> = _activeRoute.asStateFlow()

    private val _manualOrbState = MutableStateFlow(OrbState.IDLE)
    val orbState: StateFlow<OrbState> = combine(
        _manualOrbState,
        voiceManager.isListening,
        voiceManager.isSpeaking,
        settings
    ) { manual, listening, speaking, cfg ->
        when {
            manual == OrbState.ERROR -> OrbState.ERROR
            manual == OrbState.VISION -> OrbState.VISION
            manual == OrbState.THINKING -> OrbState.THINKING
            manual == OrbState.PROCESSING -> OrbState.PROCESSING
            listening -> OrbState.LISTENING
            speaking -> OrbState.SPEAKING
            cfg.wakeWordEnabled -> OrbState.WAKE_WORD
            else -> OrbState.IDLE
        }
    }.stateIn(scope, SharingStarted.Eagerly, OrbState.IDLE)

    val audioAmplitude: StateFlow<Float> = voiceManager.audioAmplitude
    val partialTranscript: StateFlow<String> = voiceManager.partialTranscript
    val isFloatingOrbRunning: StateFlow<Boolean> = FloatingOrbService.isRunning
    val isWakeServiceRunning: StateFlow<Boolean> = ForegroundVoiceService.isRunning
    val isScreenSharing: StateFlow<Boolean> = ScreenShareService.isSharing

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _lastSpokenReply = MutableStateFlow("")
    val lastSpokenReply: StateFlow<String> = _lastSpokenReply.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<ActionConfirmation?>(null)
    val pendingConfirmation: StateFlow<ActionConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _navigationEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val navigationEvents: SharedFlow<String> = _navigationEvents.asSharedFlow()

    private val _screenShareConsentRequests = MutableSharedFlow<Long>(extraBufferCapacity = 2)
    val screenShareConsentRequests: SharedFlow<Long> = _screenShareConsentRequests.asSharedFlow()

    private val _cameraScanRequests = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val cameraScanRequests: SharedFlow<String> = _cameraScanRequests.asSharedFlow()

    private val _connectionCheck = MutableStateFlow<ConnectionCheckResult?>(null)
    val connectionCheck: StateFlow<ConnectionCheckResult?> = _connectionCheck.asStateFlow()

    private val _visionAnalysis = MutableStateFlow<String?>(null)
    val visionAnalysis: StateFlow<String?> = _visionAnalysis.asStateFlow()

    private val _isVisionBusy = MutableStateFlow(false)
    val isVisionBusy: StateFlow<Boolean> = _isVisionBusy.asStateFlow()

    private val _weatherState = MutableStateFlow<WeatherInfo?>(null)
    val weatherState: StateFlow<WeatherInfo?> = _weatherState.asStateFlow()

    private val _weatherError = MutableStateFlow<String?>(null)
    val weatherError: StateFlow<String?> = _weatherError.asStateFlow()

    private val _activeWebsiteProject = MutableStateFlow<WebsiteProject?>(null)
    val activeWebsiteProject: StateFlow<WebsiteProject?> = _activeWebsiteProject.asStateFlow()

    private val _isWebsiteGenerating = MutableStateFlow(false)
    val isWebsiteGenerating: StateFlow<Boolean> = _isWebsiteGenerating.asStateFlow()

    private val _codeAssistantOutput = MutableStateFlow<String?>(null)
    val codeAssistantOutput: StateFlow<String?> = _codeAssistantOutput.asStateFlow()

    private val _isCodingBusy = MutableStateFlow(false)
    val isCodingBusy: StateFlow<Boolean> = _isCodingBusy.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _contactSearchResults = MutableStateFlow<List<ContactMatch>>(emptyList())
    val contactSearchResults: StateFlow<List<ContactMatch>> = _contactSearchResults.asStateFlow()

    private var activeVoiceSessionJob: Job? = null
    private var holdRecorder: WakeWordEngine.HoldEnrollmentRecorder? = null

    init {
        startTelemetryTicker()
        observeNotificationAlerts()
        observeWakeServiceErrors()
        refreshInstalledApps()
        refreshApiKeyFlags()
        ensureWakeWordAutoStarted()
    }

    fun setActiveRoute(route: String) {
        _activeRoute.value = route
    }

    fun isVoiceSessionActive(): Boolean =
        activeVoiceSessionJob?.isActive == true ||
            voiceManager.isListening.value ||
            voiceManager.isSpeaking.value

    fun clearStatusToast() {
        _statusToast.value = null
    }

    fun postStatusToast(msg: String) {
        _statusToast.value = msg
    }

    fun refreshPermissionsAndHardware() {
        _permissions.value = permissionManager.getAllPermissionStatuses()
        _simOptions.value = telemetryManager.getSupportedSimOptions()
        _telemetry.value = telemetryManager.collectTelemetry()
        refreshApiKeyFlags()
        ensureWakeWordAutoStarted()
    }

    private fun refreshApiKeyFlags() {
        scope.launch(Dispatchers.IO) {
            _hasGeminiApiKey.value = aiRepository.hasActiveApiKey()
            _configuredProviders.value = repository.configuredProviders()
        }
    }

    fun ensureWakeWordAutoStarted() {
        scope.launch {
            if (permissionManager.hasMicPermission()) {
                val cfg = settings.value
                if (!cfg.wakeWordEnabled) {
                    repository.updateSettings { it.copy(wakeWordEnabled = true) }
                }
                if (!ForegroundVoiceService.isRunning.value) {
                    wakeWordManager.setWakeWordActive(true)
                }
            }
        }
    }

    fun refreshInstalledApps() {
        scope.launch(Dispatchers.IO) {
            _installedApps.value = appLauncher.listLaunchableApps()
        }
    }

    private fun startTelemetryTicker() {
        scope.launch {
            while (isActive) {
                _telemetry.value = telemetryManager.collectTelemetry()
                delay(4000L)
            }
        }
    }

    private fun observeNotificationAlerts() {
        scope.launch {
            JarvisNotificationListenerService.incomingAlerts.collect { alert ->
                val cfg = settings.value
                if (cfg.notificationReaderEnabled) {
                    val spoken = if (alert.isSensitiveHidden) {
                        "New notification from ${alert.appLabel}. Content hidden by privacy mode."
                    } else {
                        "Notification from ${alert.appLabel}, ${alert.title}: ${alert.text}"
                    }
                    voiceManager.speak(spoken, cfg)
                }
            }
        }
    }

    private fun observeWakeServiceErrors() {
        scope.launch {
            ForegroundVoiceService.lastError.collect { err ->
                if (!err.isNullOrBlank()) _statusToast.value = err
            }
        }
    }

    /**
     * Triggered from ForegroundVoiceService when "Hello JARVIS" is detected (inside or outside the app).
     */
    fun handleWakeActivated() {
        if (activeVoiceSessionJob?.isActive == true) return
        if (!permissionManager.hasMicPermission()) {
            _statusToast.value = "Microphone permission required."
            return
        }

        // Show live Voice HUD overlay if user allowed Draw Over Other Apps
        if (permissionManager.canDrawOverlays()) {
            val hudIntent = Intent(appContext, FloatingOrbService::class.java).apply {
                action = FloatingOrbService.ACTION_SHOW_HUD
            }
            runCatching { ContextCompat.startForegroundService(appContext, hudIntent) }
        }

        activeVoiceSessionJob = scope.launch {
            val cfg = settings.value
            val greeting = when (cfg.language) {
                AppLanguage.BENGALI -> "হ্যালো স্যার, বলুন আমি শুনছি"
                AppLanguage.HINDI -> "नमस्ते सर, बोलिए मैं सुन रहा हूँ"
                else -> "Hello Sir, I'm listening"
            }
            _lastSpokenReply.value = greeting
            _statusToast.value = greeting
            ForegroundVoiceService.pauseForActiveCommand()
            // Speak greeting cleanly BEFORE opening SpeechRecognizer so JARVIS never hears itself
            voiceManager.speakAndAwait(greeting, cfg, timeoutMs = 4500L)
            runContinuousConversationLoop(continuous = cfg.continuousVoiceMode)
        }
    }

    fun startVoiceInteraction() {
        if (!permissionManager.hasMicPermission()) {
            _manualOrbState.value = OrbState.ERROR
            _statusToast.value = "Microphone permission required. Enable it in System Access."
            return
        }
        activeVoiceSessionJob?.cancel()
        activeVoiceSessionJob = scope.launch {
            _manualOrbState.value = OrbState.IDLE
            runContinuousConversationLoop(continuous = settings.value.continuousVoiceMode)
        }
    }

    private suspend fun runContinuousConversationLoop(continuous: Boolean) {
        try {
            var keepGoing = true
            var turns = 0
            while (keepGoing && scope.isActive && turns < 6) {
                turns++
                val cfg = settings.value
                val spoken = listenOnceSuspend(cfg.language)
                if (spoken == null) {
                    keepGoing = false
                    break
                }
                val lower = spoken.trim().lowercase()
                if (lower in setOf("stop", "exit", "bye", "cancel", "thank you", "thanks", "থামো", "বন্ধ করো", "रुको", "बंद करो")) {
                    val bye = when (cfg.language) {
                        AppLanguage.BENGALI -> "ঠিক আছে স্যার, প্রয়োজন হলে আবার ডাকবেন।"
                        AppLanguage.HINDI -> "ठीक है सर, ज़रूरत हो तो फिर बुलाइए।"
                        else -> "Standing by, Sir."
                    }
                    voiceManager.speakAndAwait(bye, cfg, 3500L)
                    keepGoing = false
                    break
                }

                val actionShouldStopLoop = executeQuerySuspending(spoken, speakOutput = true)
                keepGoing = continuous && !actionShouldStopLoop
                if (keepGoing) {
                    delay(260L)
                }
            }
        } catch (_: CancellationException) {
        } finally {
            _manualOrbState.value = OrbState.IDLE
            delay(320L)
            ForegroundVoiceService.resumeStandbyAfterCommand()
        }
    }

    private suspend fun listenOnceSuspend(language: AppLanguage): String? =
        suspendCancellableCoroutine { cont ->
            voiceManager.startListening(
                language = language,
                resumeWakeAfterFinish = false,
                onResult = { result ->
                    if (cont.isActive) cont.resume(result)
                },
                onError = { errMsg ->
                    _manualOrbState.value = OrbState.ERROR
                    _statusToast.value = errMsg
                    scope.launch {
                        delay(1400L)
                        if (_manualOrbState.value == OrbState.ERROR) _manualOrbState.value = OrbState.IDLE
                    }
                    if (cont.isActive) cont.resume(null)
                }
            )
            cont.invokeOnCancellation {
                voiceManager.stopListening(resumeWake = false)
            }
        }

    fun togglePowerSession() {
        if (voiceManager.isListening.value || voiceManager.isSpeaking.value || activeVoiceSessionJob?.isActive == true) {
            activeVoiceSessionJob?.cancel()
            voiceManager.stopListening(resumeWake = true)
            voiceManager.stopSpeaking()
            _manualOrbState.value = OrbState.IDLE
            _streamingReply.value = ""
            _statusToast.value = "JARVIS standing by"
        } else {
            val greeting = "JARVIS robotic core online. All phone systems ready."
            _statusToast.value = greeting
            voiceManager.speak(greeting, settings.value)
        }
    }

    fun submitUserQuery(
        rawText: String,
        speakOutput: Boolean = true,
        onNavigateRequested: ((String) -> Unit)? = null
    ) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        activeVoiceSessionJob?.cancel()
        activeVoiceSessionJob = scope.launch {
            executeQuerySuspending(text, speakOutput, onNavigateRequested)
        }
    }

    /**
     * Returns true if the executed action left our app / opened an external app so voice loop can yield cleanly.
     */
    private suspend fun executeQuerySuspending(
        rawText: String,
        speakOutput: Boolean,
        onNavigateRequested: ((String) -> Unit)? = null
    ): Boolean {
        val text = rawText.trim()
        if (text.isEmpty()) return false

        repository.addMessage(ChatMessage(isUser = true, text = text))
        _manualOrbState.value = OrbState.PROCESSING

        val cfg = settings.value
        val customList = repository.getCustomCommandsOnce()
        val isCodingActive = _activeRoute.value == "tools_hub_code"
        val routed = commandRouter.route(
            rawInput = text,
            preferredSimSlot = cfg.preferredSimSlot,
            customCommands = customList,
            handsFreeAutoExecute = cfg.handsFreeAutoExecute,
            isOnCodingScreen = isCodingActive
        )

        return when (routed) {
            is CommandResult.Handled -> {
                _manualOrbState.value = OrbState.IDLE
                _lastSpokenReply.value = routed.spokenReply
                repository.addMessage(
                    ChatMessage(isUser = false, text = routed.spokenReply, actionNote = routed.actionBadge)
                )
                if (speakOutput) voiceManager.speakAndAwait(routed.spokenReply, cfg)
                routed.shouldNavigateTo?.let { route ->
                    _navigationEvents.tryEmit(route)
                    onNavigateRequested?.invoke(route)
                }
                routed.actionBadge in setOf(
                    "App Launcher", "Hands-Free Call", "Hands-Free WhatsApp", "SMS",
                    "YouTube Music", "Spotify Music", "YouTube", "Web Search", "Maps"
                )
            }

            is CommandResult.NeedsConfirmation -> {
                _manualOrbState.value = OrbState.IDLE
                _pendingConfirmation.value = routed.confirmation
                _lastSpokenReply.value = routed.promptMessage
                repository.addMessage(
                    ChatMessage(isUser = false, text = routed.promptMessage, actionNote = "Confirmation")
                )
                if (speakOutput) voiceManager.speakAndAwait(routed.promptMessage, cfg)
                true
            }

            is CommandResult.AddReminder -> {
                val trigger = System.currentTimeMillis() + routed.delayMinutes * 60_000L
                val id = repository.addReminder(routed.title, trigger)
                ReminderWorker.schedule(appContext, id, routed.title, routed.delayMinutes * 60_000L)
                val msg = "Reminder saved for \"${routed.title}\" in ${routed.delayMinutes} minutes."
                _manualOrbState.value = OrbState.IDLE
                _lastSpokenReply.value = msg
                repository.addMessage(ChatMessage(isUser = false, text = msg, actionNote = "Reminder"))
                if (speakOutput) voiceManager.speakAndAwait(msg, cfg)
                false
            }

            is CommandResult.AddNote -> {
                repository.saveNote(title = routed.title, body = routed.body)
                val msg = "Saved note: ${routed.body}"
                _manualOrbState.value = OrbState.IDLE
                _lastSpokenReply.value = msg
                repository.addMessage(ChatMessage(isUser = false, text = msg, actionNote = "Notes"))
                if (speakOutput) voiceManager.speakAndAwait(msg, cfg)
                false
            }

            CommandResult.ReadNotes -> {
                val currentNotes = notes.value
                val msg = if (currentNotes.isEmpty()) "You don't have any saved notes yet."
                else currentNotes.take(5).joinToString(" • ") { "${it.title}: ${it.body}" }
                _manualOrbState.value = OrbState.IDLE
                _lastSpokenReply.value = msg
                repository.addMessage(ChatMessage(isUser = false, text = msg, actionNote = "Notes"))
                if (speakOutput) voiceManager.speakAndAwait(msg, cfg)
                false
            }

            is CommandResult.DeleteNoteByQuery -> {
                val target = notes.value.firstOrNull {
                    it.title.contains(routed.query, ignoreCase = true) ||
                        it.body.contains(routed.query, ignoreCase = true)
                }
                val msg = if (target != null) {
                    repository.deleteNote(target.id)
                    "Deleted note \"${target.title}\"."
                } else "No note matched \"${routed.query}\"."
                _manualOrbState.value = OrbState.IDLE
                _lastSpokenReply.value = msg
                repository.addMessage(ChatMessage(isUser = false, text = msg, actionNote = "Notes"))
                if (speakOutput) voiceManager.speakAndAwait(msg, cfg)
                false
            }

            CommandResult.ReadNotifications -> {
                val logs = notificationLogs.value
                val msg = when {
                    !permissionManager.isNotificationListenerEnabled() ->
                        "Notification Reader access is not enabled yet. Enable it in System Access."
                    logs.isEmpty() -> "No recent notifications captured."
                    cfg.privacyMode ->
                        "You have ${logs.size} notifications. Content is hidden while Privacy Mode is active."
                    else -> logs.take(3).joinToString(". ") { "${it.appLabel}: ${it.title}, ${it.text}" }
                }
                _manualOrbState.value = OrbState.IDLE
                _lastSpokenReply.value = msg
                repository.addMessage(ChatMessage(isUser = false, text = msg, actionNote = "Notifications"))
                if (speakOutput) voiceManager.speakAndAwait(msg, cfg)
                false
            }

            is CommandResult.FetchWeather -> {
                _manualOrbState.value = OrbState.THINKING
                val res = weatherService.fetchWeatherForCity(routed.city)
                _manualOrbState.value = OrbState.IDLE
                res.fold(
                    onSuccess = { w ->
                        _weatherState.value = w
                        val msg = "Weather in ${w.city}: ${w.temperatureC}°C, ${w.condition}, humidity ${w.humidityPercent}%, wind ${w.windKmh} km/h."
                        _lastSpokenReply.value = msg
                        repository.addMessage(ChatMessage(isUser = false, text = msg, actionNote = "Live Weather"))
                        if (speakOutput) voiceManager.speakAndAwait(msg, cfg)
                    },
                    onFailure = { e ->
                        val msg = "Weather lookup failed: ${e.localizedMessage ?: "Network unavailable"}"
                        _lastSpokenReply.value = msg
                        repository.addMessage(ChatMessage(isUser = false, text = msg, actionNote = "Weather Error"))
                    }
                )
                false
            }

            is CommandResult.OpenWebsiteBuilder -> {
                _manualOrbState.value = OrbState.IDLE
                val msg = "Opening AI Website Builder."
                _lastSpokenReply.value = msg
                repository.addMessage(ChatMessage(isUser = false, text = msg, actionNote = "Website Builder"))
                if (speakOutput) voiceManager.speakAndAwait(msg, cfg)
                _navigationEvents.tryEmit("website_builder")
                onNavigateRequested?.invoke("website_builder")
                false
            }

            is CommandResult.OpenCodeAssistant -> {
                _manualOrbState.value = OrbState.IDLE
                val prompt = routed.initialPrompt
                val msg = if (prompt.isNullOrBlank()) "Opening AI Coding Studio."
                else "Generating code in Coding Studio for \"$prompt\"."
                _lastSpokenReply.value = msg
                repository.addMessage(ChatMessage(isUser = false, text = msg, actionNote = "Coding Studio"))
                if (speakOutput) voiceManager.speak(msg, cfg)
                if (_activeRoute.value != "tools_hub_code") {
                    _navigationEvents.tryEmit("tools_hub_code")
                    onNavigateRequested?.invoke("tools_hub_code")
                }
                if (!prompt.isNullOrBlank()) {
                    runCodeAssistant(prompt, routed.mode)
                }
                false
            }

            is CommandResult.ScreenShareControl -> {
                handleScreenShareCommand(routed.action, routed.prompt, cfg, speakOutput)
            }

            is CommandResult.CameraScanRequest -> {
                _manualOrbState.value = OrbState.VISION
                val msg = "Opening Camera HUD Scanner and scanning now."
                _lastSpokenReply.value = msg
                repository.addMessage(ChatMessage(isUser = false, text = msg, actionNote = "Camera HUD"))
                if (speakOutput) voiceManager.speak(msg, cfg)
                _navigationEvents.tryEmit("camera_vision")
                onNavigateRequested?.invoke("camera_vision")
                _cameraScanRequests.tryEmit(routed.prompt)
                false
            }

            CommandResult.ForwardToAi -> runAiChatStream(text, cfg, speakOutput)
        }
    }

    private suspend fun handleScreenShareCommand(
        action: String,
        prompt: String,
        cfg: JarvisSettings,
        speakOutput: Boolean
    ): Boolean {
        return when (action) {
            "STOP" -> {
                stopScreenShareSession()
                val msg = "Screen share stopped."
                _manualOrbState.value = OrbState.IDLE
                _lastSpokenReply.value = msg
                repository.addMessage(ChatMessage(isUser = false, text = msg, actionNote = "Screen Share"))
                if (speakOutput) voiceManager.speakAndAwait(msg, cfg)
                false
            }
            "START" -> {
                if (ScreenShareService.isSharing.value) {
                    val msg = "Live screen share is already active. Ask me what is on your screen anytime."
                    _manualOrbState.value = OrbState.IDLE
                    _lastSpokenReply.value = msg
                    repository.addMessage(ChatMessage(isUser = false, text = msg, actionNote = "Screen Share"))
                    if (speakOutput) voiceManager.speakAndAwait(msg, cfg)
                } else {
                    val msg = "Requesting Android screen capture permission so JARVIS can see your screen."
                    _manualOrbState.value = OrbState.IDLE
                    _lastSpokenReply.value = msg
                    repository.addMessage(ChatMessage(isUser = false, text = msg, actionNote = "Screen Share"))
                    if (speakOutput) voiceManager.speak(msg, cfg)
                    _screenShareConsentRequests.tryEmit(System.currentTimeMillis())
                }
                false
            }
            else -> analyzeSharedScreenSuspending(
                prompt = prompt.ifBlank { "Describe everything visible on my phone screen, summarize key content, and suggest helpful next steps." },
                cfg = cfg,
                speakOutput = speakOutput
            )
        }
    }

    private suspend fun analyzeSharedScreenSuspending(
        prompt: String,
        cfg: JarvisSettings,
        speakOutput: Boolean
    ): Boolean {
        if (!ScreenShareService.isSharing.value) {
            val msg = "Screen share is off. Tap Start Now on the prompt to share your screen with JARVIS."
            _manualOrbState.value = OrbState.IDLE
            _lastSpokenReply.value = msg
            repository.addMessage(ChatMessage(isUser = false, text = msg, actionNote = "Screen Share"))
            if (speakOutput) voiceManager.speak(msg, cfg)
            _screenShareConsentRequests.tryEmit(System.currentTimeMillis())
            return false
        }

        _manualOrbState.value = OrbState.VISION
        val frame = ScreenShareService.captureCurrentScreenBitmap()
        if (frame == null) {
            _manualOrbState.value = OrbState.IDLE
            val msg = "Unable to capture screen frame right now. Please try again."
            _lastSpokenReply.value = msg
            _statusToast.value = msg
            if (speakOutput) voiceManager.speakAndAwait(msg, cfg)
            return false
        }

        val res = aiRepository.analyzeImage(frame, prompt, cfg)
        runCatching { frame.recycle() }
        _manualOrbState.value = OrbState.IDLE
        res.fold(
            onSuccess = { analysis ->
                _visionAnalysis.value = analysis
                _lastSpokenReply.value = analysis
                repository.addMessage(ChatMessage(isUser = false, text = analysis, actionNote = "Screen Share Vision"))
                if (speakOutput) voiceManager.speakAndAwait(analysis, cfg)
            },
            onFailure = { err ->
                val msg = "Screen analysis error: ${err.localizedMessage ?: "Failed"}"
                _lastSpokenReply.value = msg
                _statusToast.value = msg
                repository.addMessage(ChatMessage(isUser = false, text = msg, actionNote = "Vision Error"))
                if (speakOutput) voiceManager.speakAndAwait(msg, cfg, 4000L)
            }
        )
        return false
    }

    fun startScreenShareSession(resultCode: Int, data: Intent) {
        val intent = Intent(appContext, ScreenShareService::class.java).apply {
            putExtra(ScreenShareService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenShareService.EXTRA_RESULT_DATA, data)
        }
        ContextCompat.startForegroundService(appContext, intent)
        val msg = "Live screen share active. Say \"What is on my screen\" or tap Screen on the orb."
        _lastSpokenReply.value = msg
        _statusToast.value = msg
        voiceManager.speak(msg, settings.value)
    }

    fun stopScreenShareSession() {
        appContext.startService(
            Intent(appContext, ScreenShareService::class.java).apply { action = ScreenShareService.ACTION_STOP }
        )
    }

    fun requestScreenShareConsent() {
        _screenShareConsentRequests.tryEmit(System.currentTimeMillis())
    }

    fun captureAndAnalyzeSharedScreenOrPrompt(
        prompt: String = "Describe what is visible on my phone screen and answer concisely."
    ) {
        scope.launch {
            analyzeSharedScreenSuspending(prompt, settings.value, speakOutput = true)
        }
    }

    private suspend fun runAiChatStream(
        prompt: String,
        cfg: JarvisSettings,
        speakOutput: Boolean
    ): Boolean {
        _manualOrbState.value = OrbState.THINKING
        _streamingReply.value = ""
        val actionHint = """
If the user explicitly wants an Android device action not already handled, you may append ONE action tag at the very end:
[ACTION:OPEN_APP|App Name], [ACTION:WEB_SEARCH|query], [ACTION:YOUTUBE|query], [ACTION:CALL|contact or number], [ACTION:WHATSAPP|contact|message], [ACTION:CODE|coding prompt].
Otherwise reply naturally without any tag.
        """.trim()

        return try {
            val recentMemories = if (cfg.aiMemoryEnabled) repository.getRecentMemories() else emptyList()
            val history = chatMessages.value.dropLast(1).takeLast(8)
            var finalText = ""
            aiRepository.generateChatResponseStream(prompt, cfg, recentMemories, history, actionHint)
                .collect { chunk ->
                    _streamingReply.value = chunk.accumulatedText
                    finalText = chunk.accumulatedText
                }
            _manualOrbState.value = OrbState.IDLE
            _streamingReply.value = ""
            val (cleanText, actionTags) = GeminiApiRepository.extractActionTags(finalText)
            var triggeredExternal = false
            actionTags.forEach { (kind, payload) ->
                if (dispatchAiActionTag(kind, payload, cfg)) triggeredExternal = true
            }
            if (cleanText.isNotBlank()) {
                _lastSpokenReply.value = cleanText
                repository.addMessage(
                    ChatMessage(
                        isUser = false,
                        text = cleanText,
                        actionNote = "${cfg.aiProvider.badge} ${cfg.selectedModelId}"
                    )
                )
                if (speakOutput) voiceManager.speakAndAwait(cleanText, cfg)
            }
            triggeredExternal
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI chat error", e)
            _manualOrbState.value = OrbState.ERROR
            _streamingReply.value = ""
            val errMsg = e.localizedMessage ?: "AI API request failed."
            _lastSpokenReply.value = errMsg
            repository.addMessage(ChatMessage(isUser = false, text = errMsg, actionNote = "AI Error"))
            if (speakOutput) voiceManager.speakAndAwait(errMsg, cfg, 4000L)
            delay(1200L)
            if (_manualOrbState.value == OrbState.ERROR) _manualOrbState.value = OrbState.IDLE
            false
        }
    }

    private fun dispatchAiActionTag(kind: String, payload: String, cfg: JarvisSettings): Boolean {
        return when (kind) {
            "OPEN_APP" -> appLauncher.launchAppByName(payload) != null
            "WEB_SEARCH" -> phoneControl.openWebSearch(payload)
            "YOUTUBE" -> phoneControl.playSongOnYouTube(payload)
            "CALL" -> {
                val match = contactManager.searchContacts(payload, limit = 1).firstOrNull()
                val num = match?.phoneNumber ?: payload.filter { it.isDigit() || it == '+' }
                if (num.isNotBlank()) phoneControl.placeCallOrDial(num, cfg.preferredSimSlot) else false
            }
            "WHATSAPP" -> {
                val parts = payload.split("|", limit = 2)
                val who = parts.getOrNull(0).orEmpty()
                val msg = parts.getOrNull(1).orEmpty()
                val match = contactManager.searchContacts(who, limit = 1).firstOrNull()
                phoneControl.composeWhatsApp(match?.phoneNumber ?: who, msg, autoTapSend = cfg.handsFreeAutoExecute)
            }
            "CODE" -> {
                _navigationEvents.tryEmit("tools_hub_code")
                runCodeAssistant(payload, "GENERATE")
                false
            }
            else -> false
        }
    }

    fun confirmPendingAction() {
        val action = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        when (action) {
            is ActionConfirmation.MakeCall -> phoneControl.placeCallOrDial(action.phoneNumber, action.simSlot)
            is ActionConfirmation.SendSms -> phoneControl.composeSms(action.recipient, action.message)
            is ActionConfirmation.SendWhatsApp -> phoneControl.composeWhatsApp(action.phoneOrQuery, action.message, autoTapSend = true)
            is ActionConfirmation.AccessibilityAction -> action.onConfirm()
        }
    }

    fun dismissPendingAction() {
        _pendingConfirmation.value = null
    }

    fun analyzeCameraImage(bitmap: Bitmap?, prompt: String) {
        scope.launch {
            _isVisionBusy.value = true
            _manualOrbState.value = OrbState.VISION
            try {
                val result = aiRepository.analyzeImage(bitmap, prompt, settings.value)
                result.fold(
                    onSuccess = { text ->
                        _visionAnalysis.value = text
                        val spoken = com.example.ui.screens.VisionHudParser.parse(text).cleanDisplayText.ifBlank { text }
                        voiceManager.speak(spoken, settings.value)
                    },
                    onFailure = { e -> _visionAnalysis.value = "Vision error: ${e.localizedMessage}" }
                )
            } finally {
                _isVisionBusy.value = false
                _manualOrbState.value = OrbState.IDLE
            }
        }
    }

    fun generateWebsiteProject(siteType: String, requirements: String) {
        scope.launch {
            _isWebsiteGenerating.value = true
            _manualOrbState.value = OrbState.THINKING
            try {
                val openRouterKey = withContext(Dispatchers.IO) { repository.readOpenRouterKey() }
                val res = withContext(Dispatchers.IO) {
                    aiRepository.generateWebsite(siteType, requirements, settings.value, openRouterKey)
                }
                res.fold(
                    onSuccess = { bundle ->
                        val project = WebsiteProject(
                            name = bundle.projectName,
                            siteType = siteType,
                            prompt = requirements,
                            htmlCode = bundle.html,
                            cssCode = bundle.css,
                            jsCode = bundle.js
                        )
                        val newId = repository.saveWebsiteProject(project)
                        _activeWebsiteProject.value = project.copy(id = newId)
                        _statusToast.value = bundle.summary
                    },
                    onFailure = { e -> _statusToast.value = "Website generation failed: ${e.localizedMessage}" }
                )
            } finally {
                _isWebsiteGenerating.value = false
                _manualOrbState.value = OrbState.IDLE
            }
        }
    }

    fun selectWebsiteProject(project: WebsiteProject) {
        _activeWebsiteProject.value = project
    }

    fun updateActiveWebsiteCode(html: String, css: String, js: String) {
        val current = _activeWebsiteProject.value ?: return
        val updated = current.copy(htmlCode = html, cssCode = css, jsCode = js)
        _activeWebsiteProject.value = updated
        scope.launch { repository.saveWebsiteProject(updated) }
    }

    fun runCodeAssistant(prompt: String, mode: String) {
        scope.launch {
            _isCodingBusy.value = true
            _manualOrbState.value = OrbState.THINKING
            try {
                val res = aiRepository.assistWithCode(prompt, mode, settings.value)
                _codeAssistantOutput.value = res.getOrElse { "Error: ${it.localizedMessage}" }
            } finally {
                _isCodingBusy.value = false
                _manualOrbState.value = OrbState.IDLE
            }
        }
    }

    fun fetchWeather(city: String) {
        scope.launch {
            _weatherError.value = null
            val res = weatherService.fetchWeatherForCity(city)
            res.fold(
                onSuccess = { _weatherState.value = it },
                onFailure = { _weatherError.value = it.localizedMessage ?: "Failed to load weather" }
            )
        }
    }

    fun searchContacts(query: String) {
        scope.launch(Dispatchers.IO) {
            _contactSearchResults.value = contactManager.searchContacts(query)
        }
    }

    fun toggleFloatingOrb(): Boolean {
        if (FloatingOrbService.isRunning.value) {
            appContext.startService(
                Intent(appContext, FloatingOrbService::class.java).apply { action = FloatingOrbService.ACTION_CLOSE }
            )
            return true
        }
        if (!permissionManager.canDrawOverlays()) {
            _statusToast.value = "Display Over Other Apps permission required for Floating HUD."
            return false
        }
        ContextCompat.startForegroundService(appContext, Intent(appContext, FloatingOrbService::class.java))
        return true
    }

    fun toggleWakeWord(enabled: Boolean) {
        scope.launch {
            if (enabled && !permissionManager.hasMicPermission()) {
                _statusToast.value = "Grant Microphone Access before enabling Wake Word."
                return@launch
            }
            val ok = wakeWordManager.setWakeWordActive(enabled)
            if (ok) {
                repository.updateSettings { it.copy(wakeWordEnabled = enabled) }
                _statusToast.value = if (enabled) "Hello JARVIS background wake active" else "Wake standby paused"
            }
        }
    }

    fun startHoldWakeEnrollment() {
        if (!permissionManager.hasMicPermission()) {
            _statusToast.value = "Grant Microphone permission first."
            return
        }
        if (_isEnrollingVoiceprint.value) return
        _isEnrollingVoiceprint.value = true
        ForegroundVoiceService.pauseForActiveCommand()
        val rec = WakeWordEngine.HoldEnrollmentRecorder(appContext)
        holdRecorder = rec
        if (!rec.start()) {
            _isEnrollingVoiceprint.value = false
            holdRecorder = null
            ForegroundVoiceService.resumeStandbyAfterCommand()
            _statusToast.value = "Microphone busy; try again."
        }
    }

    fun finishHoldWakeEnrollment() {
        val rec = holdRecorder ?: return
        holdRecorder = null
        scope.launch {
            val result = rec.stopAndSave()
            _isEnrollingVoiceprint.value = false
            ForegroundVoiceService.resumeStandbyAfterCommand()
            result.fold(
                onSuccess = { count ->
                    _wakeVoiceprintCount.value = count
                    _statusToast.value = "Enrolled \"Hello JARVIS\" voiceprint ($count/5)!"
                    ensureWakeWordAutoStarted()
                },
                onFailure = { e -> _statusToast.value = e.localizedMessage ?: "Speak clearly while holding." }
            )
        }
    }

    fun cancelHoldWakeEnrollment() {
        holdRecorder?.cancel()
        holdRecorder = null
        _isEnrollingVoiceprint.value = false
        ForegroundVoiceService.resumeStandbyAfterCommand()
    }

    fun clearHelloJarvisVoiceprints() {
        scope.launch(Dispatchers.IO) {
            voiceprintStore.clear()
            _wakeVoiceprintCount.value = 0
            _statusToast.value = "Cleared enrolled Hello JARVIS voiceprints."
        }
    }

    fun saveProviderConfig(
        provider: AiProvider,
        secret: String,
        modelId: String,
        customEndpoint: String,
        userName: String
    ) {
        scope.launch {
            withContext(Dispatchers.IO) {
                repository.saveProviderKey(provider, secret.trim())
            }
            repository.updateSettings { cur ->
                val cleanModel = modelId.trim().ifBlank { provider.defaultModel }
                cur.copy(
                    userName = userName.trim().ifBlank { cur.userName },
                    aiProvider = provider,
                    selectedModelId = cleanModel,
                    selectedLiveModelId = cleanModel,
                    customAiEndpoint = if (provider == AiProvider.CUSTOM) {
                        customEndpoint.trim().ifBlank { cur.customAiEndpoint }
                    } else cur.customAiEndpoint,
                    customAiModel = if (provider == AiProvider.CUSTOM) cleanModel else cur.customAiModel,
                    openRouterEndpoint = if (provider == AiProvider.OPENROUTER) {
                        customEndpoint.trim().ifBlank { cur.openRouterEndpoint }
                    } else cur.openRouterEndpoint,
                    openRouterModel = if (provider == AiProvider.OPENROUTER) cleanModel else cur.openRouterModel
                )
            }
            refreshApiKeyFlags()
            _statusToast.value = "${provider.displayName} API key encrypted with Android Keystore"
        }
    }

    fun testAiConnection() {
        scope.launch {
            refreshApiKeyFlags()
            _connectionCheck.value = aiRepository.testConnection(settings.value)
        }
    }

    fun saveOpenRouterConfig(endpoint: String, model: String, apiKey: String) {
        scope.launch {
            withContext(Dispatchers.IO) {
                if (apiKey.isNotBlank()) repository.saveProviderKey(AiProvider.OPENROUTER, apiKey.trim())
            }
            repository.updateSettings {
                it.copy(
                    openRouterEndpoint = endpoint.trim().ifBlank { AiProvider.OPENROUTER.defaultEndpoint },
                    openRouterModel = model.trim().ifBlank { AiProvider.OPENROUTER.defaultModel }
                )
            }
            refreshApiKeyFlags()
            _statusToast.value = "OpenRouter provider updated"
        }
    }

    fun clearAllHistoryAndMemory() {
        scope.launch {
            repository.clearChatHistory()
            repository.clearAllMemories()
            repository.clearNotificationLogs()
            _statusToast.value = "History, memories, and notification logs cleared"
        }
    }

    fun wipeEncryptedVault() {
        scope.launch(Dispatchers.IO) {
            repository.clearAllEncryptedSecrets()
            refreshApiKeyFlags()
            _statusToast.value = "Encrypted credential vault wiped"
        }
    }

    companion object {
        private const val TAG = "JarvisCoreController"

        @Volatile
        private var instance: JarvisCoreController? = null

        fun getInstance(context: Context): JarvisCoreController {
            return instance ?: synchronized(this) {
                instance ?: JarvisCoreController(context.applicationContext).also { instance = it }
            }
        }
    }
}
