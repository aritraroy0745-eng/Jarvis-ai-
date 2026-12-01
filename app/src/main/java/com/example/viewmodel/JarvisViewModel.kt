package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiRepository
import com.example.ai.ConnectionCheckResult
import com.example.core.JarvisCoreController
import com.example.model.ActionConfirmation
import com.example.model.AiProvider
import com.example.model.AppLanguage
import com.example.model.DeviceTelemetry
import com.example.model.HomeScreenStyle
import com.example.model.JarvisSettings
import com.example.model.JarvisThemeStyle
import com.example.model.OrbState
import com.example.model.PermissionStatusItem
import com.example.model.PersonalityMode
import com.example.model.SimOption
import com.example.model.VoiceProfile
import com.example.model.WeatherInfo
import com.example.model.WebsiteProject
import com.example.platform.CommandRouter
import com.example.platform.ContactMatch
import com.example.platform.InstalledAppInfo
import com.example.platform.ReminderWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val core = JarvisCoreController.getInstance(application)

    val repository = core.repository
    val aiRepository: AiRepository = core.aiRepository
    val permissionManager = core.permissionManager
    val telemetryManager = core.telemetryManager
    val contactManager = core.contactManager
    val appLauncher = core.appLauncher
    val phoneControl = core.phoneControl
    val voiceManager = core.voiceManager
    val wakeWordManager = core.wakeWordManager
    val weatherService = core.weatherService

    val settings: StateFlow<JarvisSettings> = core.settings
    val chatMessages = core.chatMessages
    val memories = core.memories
    val reminders = core.reminders
    val notes = core.notes
    val websiteProjects = core.websiteProjects
    val customCommands = core.customCommands
    val notificationLogs = core.notificationLogs

    val telemetry: StateFlow<DeviceTelemetry> = core.telemetry
    val permissions: StateFlow<List<PermissionStatusItem>> = core.permissions
    val simOptions: StateFlow<List<SimOption>> = core.simOptions
    val hasGeminiApiKey: StateFlow<Boolean> = core.hasGeminiApiKey
    val configuredProviders: StateFlow<List<AiProvider>> = core.configuredProviders
    val wakeVoiceprintCount: StateFlow<Int> = core.wakeVoiceprintCount
    val isEnrollingVoiceprint: StateFlow<Boolean> = core.isEnrollingVoiceprint
    val orbState: StateFlow<OrbState> = core.orbState
    val audioAmplitude: StateFlow<Float> = core.audioAmplitude
    val partialTranscript: StateFlow<String> = core.partialTranscript
    val isFloatingOrbRunning: StateFlow<Boolean> = core.isFloatingOrbRunning
    val isWakeServiceRunning: StateFlow<Boolean> = core.isWakeServiceRunning
    val isScreenSharing: StateFlow<Boolean> = core.isScreenSharing
    val streamingReply: StateFlow<String> = core.streamingReply
    val statusToast: StateFlow<String?> = core.statusToast
    val pendingConfirmation: StateFlow<ActionConfirmation?> = core.pendingConfirmation
    val navigationEvents: SharedFlow<String> = core.navigationEvents
    val screenShareConsentRequests: SharedFlow<Long> = core.screenShareConsentRequests
    val cameraScanRequests: SharedFlow<String> = core.cameraScanRequests
    val connectionCheck: StateFlow<ConnectionCheckResult?> = core.connectionCheck
    val visionAnalysis: StateFlow<String?> = core.visionAnalysis
    val isVisionBusy: StateFlow<Boolean> = core.isVisionBusy
    val weatherState: StateFlow<WeatherInfo?> = core.weatherState
    val weatherError: StateFlow<String?> = core.weatherError
    val activeWebsiteProject: StateFlow<WebsiteProject?> = core.activeWebsiteProject
    val isWebsiteGenerating: StateFlow<Boolean> = core.isWebsiteGenerating
    val codeAssistantOutput: StateFlow<String?> = core.codeAssistantOutput
    val isCodingBusy: StateFlow<Boolean> = core.isCodingBusy
    val installedApps: StateFlow<List<InstalledAppInfo>> = core.installedApps
    val contactSearchResults: StateFlow<List<ContactMatch>> = core.contactSearchResults

    fun setActiveRoute(route: String) = core.setActiveRoute(route)

    fun refreshPermissionsAndHardware() = core.refreshPermissionsAndHardware()

    fun refreshInstalledApps() = core.refreshInstalledApps()

    fun clearStatusToast() = core.clearStatusToast()

    fun ensureWakeWordAutoStarted() = core.ensureWakeWordAutoStarted()

    fun togglePowerSession() = core.togglePowerSession()

    fun isVoiceSessionActive(): Boolean = core.isVoiceSessionActive()

    fun startVoiceInteraction() = core.startVoiceInteraction()

    fun startScreenShareSession(resultCode: Int, data: Intent) =
        core.startScreenShareSession(resultCode, data)

    fun stopScreenShareSession() = core.stopScreenShareSession()

    fun requestScreenShareConsent() = core.requestScreenShareConsent()

    fun analyzeSharedScreenNow() = core.captureAndAnalyzeSharedScreenOrPrompt()

    fun submitUserQuery(
        rawText: String,
        speakOutput: Boolean = true,
        onNavigateRequested: ((String) -> Unit)? = null
    ) = core.submitUserQuery(rawText, speakOutput, onNavigateRequested)

    fun confirmPendingAction() = core.confirmPendingAction()

    fun dismissPendingAction() = core.dismissPendingAction()

    fun analyzeCameraImage(bitmap: Bitmap?, prompt: String) =
        core.analyzeCameraImage(bitmap, prompt)

    fun generateWebsiteProject(siteType: String, requirements: String) =
        core.generateWebsiteProject(siteType, requirements)

    fun selectWebsiteProject(project: WebsiteProject) = core.selectWebsiteProject(project)

    fun updateActiveWebsiteCode(html: String, css: String, js: String) =
        core.updateActiveWebsiteCode(html, css, js)

    fun runCodeAssistant(prompt: String, mode: String) =
        core.runCodeAssistant(prompt, mode)

    fun fetchWeather(city: String) = core.fetchWeather(city)

    fun searchContacts(query: String) = core.searchContacts(query)

    fun toggleFloatingOrb(): Boolean = core.toggleFloatingOrb()

    fun toggleWakeWord(enabled: Boolean) = core.toggleWakeWord(enabled)

    fun startHoldWakeEnrollment() = core.startHoldWakeEnrollment()

    fun finishHoldWakeEnrollment() = core.finishHoldWakeEnrollment()

    fun cancelHoldWakeEnrollment() = core.cancelHoldWakeEnrollment()

    fun clearHelloJarvisVoiceprints() = core.clearHelloJarvisVoiceprints()

    fun editNote(id: Long, title: String, body: String) {
        viewModelScope.launch {
            repository.saveNote(id = id, title = title, body = body)
            core.postStatusToast("Note updated")
        }
    }

    // Settings updates
    fun updateUserName(name: String) = viewModelScope.launch {
        repository.updateSettings { it.copy(userName = name) }
    }

    fun updateAiProvider(provider: AiProvider) = viewModelScope.launch {
        repository.updateSettings { cur ->
            val nextModel = when (provider) {
                AiProvider.OPENROUTER -> cur.openRouterModel.ifBlank { provider.defaultModel }
                AiProvider.CUSTOM -> cur.customAiModel.ifBlank { provider.defaultModel }
                else -> provider.defaultModel
            }
            cur.copy(
                aiProvider = provider,
                selectedModelId = nextModel,
                selectedLiveModelId = nextModel
            )
        }
    }

    fun updateModelId(id: String) = viewModelScope.launch {
        repository.updateSettings { cur ->
            when (cur.aiProvider) {
                AiProvider.OPENROUTER -> cur.copy(selectedModelId = id, openRouterModel = id)
                AiProvider.CUSTOM -> cur.copy(selectedModelId = id, customAiModel = id)
                else -> cur.copy(selectedModelId = id)
            }
        }
    }

    fun updateLiveModelId(id: String) = viewModelScope.launch {
        repository.updateSettings { it.copy(selectedLiveModelId = id) }
    }

    fun updateCustomAiEndpoint(endpoint: String) = viewModelScope.launch {
        repository.updateSettings { cur ->
            if (cur.aiProvider == AiProvider.OPENROUTER) {
                cur.copy(openRouterEndpoint = endpoint)
            } else {
                cur.copy(customAiEndpoint = endpoint)
            }
        }
    }

    fun updateCustomAiModel(model: String) = viewModelScope.launch {
        repository.updateSettings { cur ->
            cur.copy(customAiModel = model, selectedModelId = model)
        }
    }

    fun updateVoiceProfile(v: VoiceProfile) = viewModelScope.launch {
        repository.updateSettings { it.copy(voiceProfile = v) }
    }

    fun updateSpeechSpeed(v: Float) = viewModelScope.launch {
        repository.updateSettings { it.copy(speechSpeed = v) }
    }

    fun updateVoicePitch(v: Float) = viewModelScope.launch {
        repository.updateSettings { it.copy(voicePitch = v) }
    }

    fun updateSpeakingVolume(v: Float) = viewModelScope.launch {
        repository.updateSettings { it.copy(speakingVolume = v) }
    }

    fun updateLanguage(lang: AppLanguage) = viewModelScope.launch {
        repository.updateSettings { it.copy(language = lang) }
    }

    fun updatePreferredSim(slot: Int) = viewModelScope.launch {
        repository.updateSettings { it.copy(preferredSimSlot = slot) }
    }

    fun updatePersonality(p: PersonalityMode) = viewModelScope.launch {
        repository.updateSettings { it.copy(personality = p) }
    }

    fun updateHomeStyle(style: HomeScreenStyle) = viewModelScope.launch {
        repository.updateSettings { it.copy(homeStyle = style) }
    }

    fun updateThemeStyle(theme: JarvisThemeStyle) = viewModelScope.launch {
        repository.updateSettings { it.copy(themeStyle = theme) }
    }

    fun updatePrivacyMode(enabled: Boolean) = viewModelScope.launch {
        repository.updateSettings { it.copy(privacyMode = enabled) }
    }

    fun updateAiMemoryEnabled(enabled: Boolean) = viewModelScope.launch {
        repository.updateSettings { it.copy(aiMemoryEnabled = enabled) }
    }

    fun updateAccessibilityMaster(enabled: Boolean) = viewModelScope.launch {
        repository.updateSettings { it.copy(accessibilityMasterEnabled = enabled) }
    }

    fun updateNotificationReaderEnabled(enabled: Boolean) = viewModelScope.launch {
        repository.updateSettings { it.copy(notificationReaderEnabled = enabled) }
    }

    fun updateLowPowerOrb(enabled: Boolean) = viewModelScope.launch {
        repository.updateSettings { it.copy(lowPowerOrbMode = enabled) }
    }

    fun updateHandsFreeAutoExecute(enabled: Boolean) = viewModelScope.launch {
        repository.updateSettings { it.copy(handsFreeAutoExecute = enabled) }
    }

    fun updateContinuousVoiceMode(enabled: Boolean) = viewModelScope.launch {
        repository.updateSettings { it.copy(continuousVoiceMode = enabled) }
    }

    fun toggleAllowedNotificationPackage(pkg: String) = viewModelScope.launch {
        repository.updateSettings { cfg ->
            val next = cfg.allowedNotificationPackages.toMutableSet()
            if (!next.add(pkg)) next.remove(pkg)
            cfg.copy(allowedNotificationPackages = next)
        }
    }

    fun saveEmergencyContact(name: String, number: String) = viewModelScope.launch {
        repository.updateSettings {
            it.copy(emergencyContactName = name.trim(), emergencyContactNumber = number.trim())
        }
        core.postStatusToast("Emergency contact saved")
    }

    fun saveProviderConfig(
        provider: AiProvider,
        secret: String,
        modelId: String,
        customEndpoint: String,
        userName: String
    ) = core.saveProviderConfig(provider, secret, modelId, customEndpoint, userName)

    fun saveEncryptedApiConfig(secret: String, userName: String) {
        val current = settings.value
        core.saveProviderConfig(
            provider = current.aiProvider,
            secret = secret,
            modelId = current.selectedModelId,
            customEndpoint = current.customAiEndpoint,
            userName = userName
        )
    }

    suspend fun readProviderKey(provider: AiProvider): String = withContext(Dispatchers.IO) {
        repository.readProviderKey(provider)
    }

    fun saveOpenRouterConfig(endpoint: String, model: String, apiKey: String) =
        core.saveOpenRouterConfig(endpoint, model, apiKey)

    fun testAiConnection() = core.testAiConnection()

    fun clearAllHistoryAndMemory() = core.clearAllHistoryAndMemory()

    fun wipeEncryptedVault() = core.wipeEncryptedVault()

    fun addManualReminder(title: String, delayMinutes: Long) {
        viewModelScope.launch {
            if (title.isBlank()) return@launch
            val id = repository.addReminder(title, System.currentTimeMillis() + delayMinutes * 60_000L)
            ReminderWorker.schedule(getApplication(), id, title, delayMinutes * 60_000L)
            core.postStatusToast("Reminder scheduled in $delayMinutes min")
        }
    }

    fun addManualMemory(title: String, content: String) {
        viewModelScope.launch {
            if (title.isNotBlank() && content.isNotBlank()) {
                repository.addMemory(title, content)
                core.postStatusToast("Memory saved locally")
            }
        }
    }

    fun getAppVersionLabel(): Pair<String, String> {
        return try {
            val ctx = getApplication<Application>()
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            (info.versionName ?: "1.0") to code.toString()
        } catch (_: Exception) {
            "1.0" to "1"
        }
    }

    // Never release core voiceManager in ViewModel onCleared — foreground wake & overlay outlive Activity.
}
