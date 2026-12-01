package com.example

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.model.AiProvider
import com.example.model.PermissionCategory
import com.example.service.FloatingOrbService
import com.example.service.ForegroundVoiceService
import com.example.ui.components.ActionConfirmationDialog
import com.example.ui.screens.AccessibilityAutomationScreen
import com.example.ui.screens.AdvancedControlsDialog
import com.example.ui.screens.CameraVisionScreen
import com.example.ui.screens.CodingStudioScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NotificationReaderScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SystemAccessScreen
import com.example.ui.screens.ToolsHubScreen
import com.example.ui.screens.WebsiteBuilderScreen
import com.example.ui.theme.JarvisTheme
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.JarvisViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object JarvisRoutes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val SYSTEM_ACCESS = "system_access"
    const val CAMERA_VISION = "camera_vision"
    const val VISION_GALLERY = "vision_gallery"
    const val WEBSITE_BUILDER = "website_builder"
    const val NOTIFICATION_READER = "notification_reader"
    const val ACCESSIBILITY = "accessibility"
    const val TOOLS_HUB = "tools_hub"
    const val CODE_ASSISTANT = "tools_hub_code"
}

class MainActivity : ComponentActivity() {

    private var pendingVoiceTrigger by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleLaunchExtras(intent)
        setContent {
            val viewModel: JarvisViewModel = viewModel()
            JarvisRootApp(
                viewModel = viewModel,
                triggerVoiceOnResume = pendingVoiceTrigger,
                onVoiceTriggerConsumed = { pendingVoiceTrigger = false }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchExtras(intent)
    }

    private fun handleLaunchExtras(intent: Intent?) {
        // NOTE: EXTRA_WAKE_TRIGGERED is handled authoritatively inside ForegroundVoiceService -> handleWakeActivated().
        // Re-triggering startVoiceInteraction() here would cancel the active wake greeting and create double-wake race conditions.
        if (intent?.action == Intent.ACTION_ASSIST ||
            intent?.getBooleanExtra(FloatingOrbService.EXTRA_START_MIC, false) == true
        ) {
            pendingVoiceTrigger = true
        }
    }
}

@Composable
fun JarvisRootApp(
    viewModel: JarvisViewModel,
    triggerVoiceOnResume: Boolean,
    onVoiceTriggerConsumed: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val simOptions by viewModel.simOptions.collectAsStateWithLifecycle()
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val audioAmplitude by viewModel.audioAmplitude.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val messages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val isFloatingOrbRunning by viewModel.isFloatingOrbRunning.collectAsStateWithLifecycle()
    val isWakeServiceRunning by viewModel.isWakeServiceRunning.collectAsStateWithLifecycle()
    val isScreenSharing by viewModel.isScreenSharing.collectAsStateWithLifecycle()
    val statusToast by viewModel.statusToast.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val connectionCheck by viewModel.connectionCheck.collectAsStateWithLifecycle()
    val visionAnalysis by viewModel.visionAnalysis.collectAsStateWithLifecycle()
    val isVisionBusy by viewModel.isVisionBusy.collectAsStateWithLifecycle()
    val weather by viewModel.weatherState.collectAsStateWithLifecycle()
    val weatherError by viewModel.weatherError.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeWebsiteProject.collectAsStateWithLifecycle()
    val savedProjects by viewModel.websiteProjects.collectAsStateWithLifecycle()
    val isWebsiteGenerating by viewModel.isWebsiteGenerating.collectAsStateWithLifecycle()
    val codeOutput by viewModel.codeAssistantOutput.collectAsStateWithLifecycle()
    val isCodingBusy by viewModel.isCodingBusy.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val contacts by viewModel.contactSearchResults.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val customCommands by viewModel.customCommands.collectAsStateWithLifecycle()
    val notificationLogs by viewModel.notificationLogs.collectAsStateWithLifecycle()
    val hasGeminiApiKey by viewModel.hasGeminiApiKey.collectAsStateWithLifecycle()
    val configuredProviders by viewModel.configuredProviders.collectAsStateWithLifecycle()
    val wakeVoiceprintCount by viewModel.wakeVoiceprintCount.collectAsStateWithLifecycle()
    val isEnrollingVoiceprint by viewModel.isEnrollingVoiceprint.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showAdvancedDialog by remember { mutableStateOf(false) }
    var cameraScanTriggerCount by remember { mutableIntStateOf(0) }
    var cameraScanPrompt by remember { mutableStateOf<String?>(null) }

    val multiPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissionsAndHardware()
    }

    val singlePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissionsAndHardware()
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissionsAndHardware()
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.startScreenShareSession(result.resultCode, result.data!!)
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Screen share consent was cancelled.")
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndHardware()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(navController) {
        navController.currentBackStackEntryFlow.collect { entry ->
            viewModel.setActiveRoute(entry.destination.route ?: JarvisRoutes.HOME)
        }
    }

    LaunchedEffect(triggerVoiceOnResume) {
        if (triggerVoiceOnResume) {
            onVoiceTriggerConsumed()
            if (!viewModel.isVoiceSessionActive()) {
                viewModel.startVoiceInteraction()
            }
        }
    }

    LaunchedEffect(statusToast) {
        statusToast?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusToast()
        }
    }

    LaunchedEffect(navController) {
        viewModel.navigationEvents.collect { route ->
            if (navController.currentDestination?.route != route) {
                navController.navigate(route)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.screenShareConsentRequests.collect {
            val projectionManager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            if (projectionManager != null) {
                screenCaptureLauncher.launch(projectionManager.createScreenCaptureIntent())
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.cameraScanRequests.collect { prompt ->
            cameraScanPrompt = prompt
            cameraScanTriggerCount++
        }
    }

    JarvisTheme(themeStyle = settings.themeStyle) {
        val palette = LocalJarvisPalette.current

        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = JarvisRoutes.HOME
            ) {
                composable(JarvisRoutes.HOME) {
                    HomeScreen(
                        settings = settings,
                        telemetry = telemetry,
                        orbState = orbState,
                        audioAmplitude = audioAmplitude,
                        partialTranscript = partialTranscript,
                        streamingReply = streamingReply,
                        messages = messages,
                        isFloatingOrbRunning = isFloatingOrbRunning,
                        isWakeServiceRunning = isWakeServiceRunning,
                        isScreenSharing = isScreenSharing,
                        isGeminiConfigured = hasGeminiApiKey,
                        wakeVoiceprintCount = wakeVoiceprintCount,
                        isEnrollingVoiceprint = isEnrollingVoiceprint,
                        missingPermissionsCount = permissions.count { !it.isGranted },
                        onOpenSettings = { navController.navigate(JarvisRoutes.SETTINGS) },
                        onOpenCamera = { navController.navigate(JarvisRoutes.CAMERA_VISION) },
                        onOpenVisionGallery = { navController.navigate(JarvisRoutes.VISION_GALLERY) },
                        onStartVoice = {
                            if (viewModel.permissionManager.hasMicPermission()) {
                                viewModel.startVoiceInteraction()
                            } else {
                                singlePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onTogglePower = { viewModel.togglePowerSession() },
                        onSendText = { text ->
                            viewModel.submitUserQuery(
                                rawText = text,
                                speakOutput = true
                            )
                        },
                        onOpenAdvancedControls = { showAdvancedDialog = true },
                        onOpenSystemAccess = { navController.navigate(JarvisRoutes.SYSTEM_ACCESS) },
                        onOpenToolsHub = { navController.navigate(JarvisRoutes.TOOLS_HUB) },
                        onOpenWebsiteBuilder = { navController.navigate(JarvisRoutes.WEBSITE_BUILDER) },
                        onOpenNotificationReader = { navController.navigate(JarvisRoutes.NOTIFICATION_READER) },
                        onOpenAccessibilityPanel = { navController.navigate(JarvisRoutes.ACCESSIBILITY) },
                        onToggleFloatingOrb = {
                            val ok = viewModel.toggleFloatingOrb()
                            if (!ok) {
                                val intent = viewModel.permissionManager.buildSpecialSettingsIntent(PermissionCategory.OVERLAY)
                                navController.context.startActivity(intent)
                            }
                        },
                        onToggleWakeWord = { enable ->
                            if (enable && !viewModel.permissionManager.hasMicPermission()) {
                                singlePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                viewModel.toggleWakeWord(enable)
                            }
                        },
                        onToggleScreenShare = {
                            if (isScreenSharing) {
                                viewModel.stopScreenShareSession()
                            } else {
                                viewModel.requestScreenShareConsent()
                            }
                        },
                        onAnalyzeSharedScreen = viewModel::analyzeSharedScreenNow,
                        onStartHoldEnroll = {
                            if (!viewModel.permissionManager.hasMicPermission()) {
                                singlePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                viewModel.startHoldWakeEnrollment()
                            }
                        },
                        onFinishHoldEnroll = { viewModel.finishHoldWakeEnrollment() },
                        onCancelHoldEnroll = { viewModel.cancelHoldWakeEnrollment() },
                        onOpenCodingStudio = { navController.navigate(JarvisRoutes.CODE_ASSISTANT) }
                    )
                }

                composable(JarvisRoutes.SETTINGS) {
                    var storedApiSecret by remember { mutableStateOf("") }
                    var storedProviderKeys by remember { mutableStateOf<Map<AiProvider, String>>(emptyMap()) }
                    LaunchedEffect(configuredProviders) {
                        withContext(Dispatchers.IO) {
                            storedApiSecret = viewModel.repository.readApiConfigSecret()
                            storedProviderKeys = AiProvider.entries.associateWith { p ->
                                viewModel.repository.readProviderKey(p)
                            }
                        }
                    }
                    SettingsScreen(
                        settings = settings,
                        simOptions = simOptions,
                        appVersion = viewModel.getAppVersionLabel(),
                        storedApiKeyInitial = storedApiSecret,
                        storedProviderKeys = storedProviderKeys,
                        configuredProviders = configuredProviders,
                        connectionCheck = connectionCheck,
                        isGeminiConfigured = hasGeminiApiKey,
                        wakeVoiceprintCount = wakeVoiceprintCount,
                        isEnrollingVoiceprint = isEnrollingVoiceprint,
                        onBack = { navController.popBackStack() },
                        onOpenSystemAccess = { navController.navigate(JarvisRoutes.SYSTEM_ACCESS) },
                        onPreviewVoice = { viewModel.voiceManager.previewVoice(settings) },
                        onTestConnection = { viewModel.testAiConnection() },
                        onSaveApiConfig = { secret, userName ->
                            viewModel.saveEncryptedApiConfig(secret, userName)
                        },
                        onSaveProviderConfig = viewModel::saveProviderConfig,
                        onUpdateAiProvider = viewModel::updateAiProvider,
                        onUpdateModelId = viewModel::updateModelId,
                        onUpdateLiveModelId = viewModel::updateLiveModelId,
                        onUpdateVoiceProfile = viewModel::updateVoiceProfile,
                        onUpdateSpeechSpeed = viewModel::updateSpeechSpeed,
                        onUpdateVoicePitch = viewModel::updateVoicePitch,
                        onUpdateSpeakingVolume = viewModel::updateSpeakingVolume,
                        onUpdateLanguage = viewModel::updateLanguage,
                        onUpdatePreferredSim = viewModel::updatePreferredSim,
                        onUpdatePersonality = viewModel::updatePersonality,
                        onUpdateHomeStyle = viewModel::updateHomeStyle,
                        onUpdateThemeStyle = viewModel::updateThemeStyle,
                        onToggleWakeWord = { enable ->
                            if (enable && !viewModel.permissionManager.hasMicPermission()) {
                                singlePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                viewModel.toggleWakeWord(enable)
                            }
                        },
                        onToggleLowPowerOrb = viewModel::updateLowPowerOrb,
                        onToggleHandsFreeAutoExecute = viewModel::updateHandsFreeAutoExecute,
                        onToggleContinuousVoiceMode = viewModel::updateContinuousVoiceMode,
                        onStartHoldEnroll = {
                            if (!viewModel.permissionManager.hasMicPermission()) {
                                singlePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                viewModel.startHoldWakeEnrollment()
                            }
                        },
                        onFinishHoldEnroll = { viewModel.finishHoldWakeEnrollment() },
                        onCancelHoldEnroll = { viewModel.cancelHoldWakeEnrollment() },
                        onClearVoiceprints = viewModel::clearHelloJarvisVoiceprints
                    )
                }

                composable(JarvisRoutes.SYSTEM_ACCESS) {
                    val launchCategoryAction: (PermissionCategory) -> Unit = { category ->
                        launchPermissionCategoryIntent(
                            context = navController.context,
                            category = category,
                            viewModel = viewModel,
                            singlePermLauncher = singlePermLauncher,
                            multiPermLauncher = multiPermLauncher,
                            roleLauncher = roleLauncher
                        )
                    }
                    SystemAccessScreen(
                        permissions = permissions,
                        onBack = { navController.popBackStack() },
                        onRefresh = { viewModel.refreshPermissionsAndHardware() },
                        onGiveAllPermissions = {
                            val missing = viewModel.permissionManager.runtimePermissionsToRequest()
                            if (missing.isNotEmpty()) {
                                multiPermLauncher.launch(missing.toTypedArray())
                            } else {
                                scope.launch {
                                    snackbarHostState.showSnackbar("All runtime permissions granted. Use Step-by-Step Setup for special OS access.")
                                }
                            }
                        },
                        onNextMissingPermission = {
                            val runtimeMissing = viewModel.permissionManager.runtimePermissionsToRequest()
                            if (runtimeMissing.isNotEmpty()) {
                                multiPermLauncher.launch(runtimeMissing.toTypedArray())
                            } else {
                                val nextSpecial = listOf(
                                    PermissionCategory.OVERLAY,
                                    PermissionCategory.BATTERY,
                                    PermissionCategory.WRITE_SETTINGS,
                                    PermissionCategory.ACCESSIBILITY,
                                    PermissionCategory.NOTIFICATIONS,
                                    PermissionCategory.DEFAULT_ASSISTANT
                                ).firstOrNull { cat ->
                                    permissions.firstOrNull { it.category == cat }?.isGranted == false
                                }
                                if (nextSpecial != null) {
                                    launchCategoryAction(nextSpecial)
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("All JARVIS permissions are active!")
                                    }
                                }
                            }
                        },
                        onRequestCategory = launchCategoryAction
                    )
                }

                composable(JarvisRoutes.CAMERA_VISION) {
                    CameraVisionScreen(
                        startWithPicker = false,
                        visionAnalysis = visionAnalysis,
                        isBusy = isVisionBusy,
                        isGeminiConfigured = hasGeminiApiKey,
                        autoScanTriggerCount = cameraScanTriggerCount,
                        autoScanPrompt = cameraScanPrompt,
                        onStartVoiceScan = {
                            if (viewModel.permissionManager.hasMicPermission()) {
                                viewModel.startVoiceInteraction()
                            } else {
                                singlePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onBack = { navController.popBackStack() },
                        onAnalyzeBitmap = viewModel::analyzeCameraImage
                    )
                }

                composable(JarvisRoutes.VISION_GALLERY) {
                    CameraVisionScreen(
                        startWithPicker = true,
                        visionAnalysis = visionAnalysis,
                        isBusy = isVisionBusy,
                        isGeminiConfigured = hasGeminiApiKey,
                        onStartVoiceScan = {
                            if (viewModel.permissionManager.hasMicPermission()) {
                                viewModel.startVoiceInteraction()
                            } else {
                                singlePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onBack = { navController.popBackStack() },
                        onAnalyzeBitmap = viewModel::analyzeCameraImage
                    )
                }

                composable(JarvisRoutes.WEBSITE_BUILDER) {
                    var openRouterKey by remember { mutableStateOf("") }
                    LaunchedEffect(Unit) {
                        openRouterKey = withContext(Dispatchers.IO) {
                            viewModel.repository.readOpenRouterKey()
                        }
                    }
                    WebsiteBuilderScreen(
                        settings = settings,
                        activeProject = activeProject,
                        savedProjects = savedProjects,
                        isGenerating = isWebsiteGenerating,
                        storedOpenRouterKey = openRouterKey,
                        isGeminiConfigured = hasGeminiApiKey,
                        onBack = { navController.popBackStack() },
                        onGenerate = viewModel::generateWebsiteProject,
                        onSaveEdits = viewModel::updateActiveWebsiteCode,
                        onSelectProject = viewModel::selectWebsiteProject,
                        onSaveOpenRouter = viewModel::saveOpenRouterConfig
                    )
                }

                composable(JarvisRoutes.NOTIFICATION_READER) {
                    NotificationReaderScreen(
                        settings = settings,
                        isListenerPermissionGranted = viewModel.permissionManager.isNotificationListenerEnabled(),
                        logs = notificationLogs,
                        onBack = { navController.popBackStack() },
                        onOpenListenerSettings = {
                            navController.context.startActivity(
                                viewModel.permissionManager.buildSpecialSettingsIntent(PermissionCategory.NOTIFICATIONS)
                            )
                        },
                        onToggleReaderEnabled = viewModel::updateNotificationReaderEnabled,
                        onTogglePrivacyMode = viewModel::updatePrivacyMode,
                        onTogglePackage = viewModel::toggleAllowedNotificationPackage,
                        onSpeakSummary = {
                            val summary = if (notificationLogs.isEmpty()) {
                                "There are no captured notifications."
                            } else if (settings.privacyMode) {
                                "You have ${notificationLogs.size} captured notifications. Details hidden in privacy mode."
                            } else {
                                notificationLogs.take(3).joinToString(". ") { "${it.appLabel}: ${it.title}, ${it.text}" }
                            }
                            viewModel.voiceManager.speak(summary, settings)
                        },
                        onClearLogs = {
                            scope.launch { viewModel.repository.clearNotificationLogs() }
                        }
                    )
                }

                composable(JarvisRoutes.ACCESSIBILITY) {
                    AccessibilityAutomationScreen(
                        masterEnabled = settings.accessibilityMasterEnabled,
                        onToggleMaster = viewModel::updateAccessibilityMaster,
                        onOpenAccessibilitySettings = {
                            navController.context.startActivity(
                                viewModel.permissionManager.buildSpecialSettingsIntent(PermissionCategory.ACCESSIBILITY)
                            )
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(JarvisRoutes.TOOLS_HUB) {
                    ToolsHubScreen(
                        initialTab = 0,
                        settings = settings,
                        telemetry = telemetry,
                        installedApps = installedApps,
                        contacts = contacts,
                        reminders = reminders,
                        notes = notes,
                        memories = memories,
                        customCommands = customCommands,
                        weather = weather,
                        weatherError = weatherError,
                        codeAssistantOutput = codeOutput,
                        isGeminiConfigured = hasGeminiApiKey,
                        phoneControl = viewModel.phoneControl,
                        contactManager = viewModel.contactManager,
                        appLauncher = viewModel.appLauncher,
                        onSearchContacts = viewModel::searchContacts,
                        onAddReminder = viewModel::addManualReminder,
                        onToggleReminder = { id, done ->
                            scope.launch { viewModel.repository.setReminderCompleted(id, done) }
                        },
                        onDeleteReminder = { id ->
                            scope.launch { viewModel.repository.deleteReminder(id) }
                        },
                        onSaveNote = { t, b ->
                            scope.launch { viewModel.repository.saveNote(title = t, body = b) }
                        },
                        onEditNote = viewModel::editNote,
                        onDeleteNote = { id ->
                            scope.launch { viewModel.repository.deleteNote(id) }
                        },
                        onAddMemory = viewModel::addManualMemory,
                        onDeleteMemory = { id ->
                            scope.launch { viewModel.repository.deleteMemory(id) }
                        },
                        onAddCustomCommand = { trig, type, payload ->
                            scope.launch { viewModel.repository.addCustomCommand(trig, type, payload) }
                        },
                        onDeleteCustomCommand = { id ->
                            scope.launch { viewModel.repository.deleteCustomCommand(id) }
                        },
                        onFetchWeather = viewModel::fetchWeather,
                        onRunCodeAssist = viewModel::runCodeAssistant,
                        onSaveEmergencyContact = viewModel::saveEmergencyContact,
                        onToggleAiMemory = viewModel::updateAiMemoryEnabled,
                        onTogglePrivacyMode = viewModel::updatePrivacyMode,
                        onClearAllHistory = viewModel::clearAllHistoryAndMemory,
                        onWipeVault = viewModel::wipeEncryptedVault,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(JarvisRoutes.CODE_ASSISTANT) {
                    CodingStudioScreen(
                        settings = settings,
                        orbState = orbState,
                        audioAmplitude = audioAmplitude,
                        partialTranscript = partialTranscript,
                        codeOutput = codeOutput,
                        isBusy = isCodingBusy,
                        isAiConfigured = hasGeminiApiKey,
                        onBack = { navController.popBackStack() },
                        onStartVoiceCoding = {
                            if (viewModel.permissionManager.hasMicPermission()) {
                                viewModel.startVoiceInteraction()
                            } else {
                                singlePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onGenerateCode = viewModel::runCodeAssistant,
                        onShowMessage = { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    )
                }
            }

            if (showAdvancedDialog) {
                AdvancedControlsDialog(
                    isNotificationReaderActive = viewModel.permissionManager.isNotificationListenerEnabled(),
                    isAccessibilityEnabled = viewModel.permissionManager.isAccessibilityServiceEnabled(),
                    isFloatingOrbRunning = isFloatingOrbRunning,
                    onDismiss = { showAdvancedDialog = false },
                    onOpenNotificationReader = { navController.navigate(JarvisRoutes.NOTIFICATION_READER) },
                    onOpenWebsiteBuilder = { navController.navigate(JarvisRoutes.WEBSITE_BUILDER) },
                    onOpenAccessibility = { navController.navigate(JarvisRoutes.ACCESSIBILITY) },
                    onToggleFloatingOrb = {
                        val ok = viewModel.toggleFloatingOrb()
                        if (!ok) {
                            navController.context.startActivity(
                                viewModel.permissionManager.buildSpecialSettingsIntent(PermissionCategory.OVERLAY)
                            )
                        }
                    }
                )
            }

            pendingConfirmation?.let { conf ->
                ActionConfirmationDialog(
                    confirmation = conf,
                    onConfirm = viewModel::confirmPendingAction,
                    onDismiss = viewModel::dismissPendingAction
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp, start = 16.dp, end = 16.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = palette.backgroundSurface,
                    contentColor = palette.textPrimary
                )
            }
        }
    }
}

private fun launchPermissionCategoryIntent(
    context: Context,
    category: PermissionCategory,
    viewModel: JarvisViewModel,
    singlePermLauncher: ActivityResultLauncher<String>,
    multiPermLauncher: ActivityResultLauncher<Array<String>>,
    roleLauncher: ActivityResultLauncher<Intent>
) {
    when (category) {
        PermissionCategory.MICROPHONE -> singlePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        PermissionCategory.CAMERA -> singlePermLauncher.launch(Manifest.permission.CAMERA)
        PermissionCategory.CONTACTS -> multiPermLauncher.launch(
            arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
        )
        PermissionCategory.PHONE_SIM -> multiPermLauncher.launch(
            arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE)
        )
        PermissionCategory.NOTIFICATIONS -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !viewModel.permissionManager.hasNotificationPostPermission()
            ) {
                singlePermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                context.startActivity(viewModel.permissionManager.buildSpecialSettingsIntent(category))
            }
        }
        PermissionCategory.DEFAULT_ASSISTANT -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = context.getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT) &&
                    !rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)
                ) {
                    roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT))
                } else {
                    context.startActivity(viewModel.permissionManager.buildSpecialSettingsIntent(category))
                }
            } else {
                context.startActivity(viewModel.permissionManager.buildSpecialSettingsIntent(category))
            }
        }
        else -> context.startActivity(viewModel.permissionManager.buildSpecialSettingsIntent(category))
    }
}
