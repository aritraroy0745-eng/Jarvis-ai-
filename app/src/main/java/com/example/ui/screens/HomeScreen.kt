package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ChatMessage
import com.example.model.DeviceTelemetry
import com.example.model.HomeScreenStyle
import com.example.model.JarvisSettings
import com.example.model.OrbState
import com.example.ui.components.GeminiApiStatusBanner
import com.example.ui.components.HoldToEnrollWakeButton
import com.example.ui.components.HolographicOrbRenderer
import com.example.ui.components.JarvisGlassCard
import com.example.ui.components.LiveSensorStatusPill
import com.example.ui.components.RoboticHudBackground
import com.example.ui.components.VoiceFlowVisualizer
import com.example.ui.theme.LocalJarvisPalette

@Composable
fun HomeScreen(
    settings: JarvisSettings,
    telemetry: DeviceTelemetry,
    orbState: OrbState,
    audioAmplitude: Float,
    partialTranscript: String,
    streamingReply: String,
    messages: List<ChatMessage>,
    isFloatingOrbRunning: Boolean,
    isWakeServiceRunning: Boolean,
    isScreenSharing: Boolean = false,
    isGeminiConfigured: Boolean = false,
    wakeVoiceprintCount: Int = 0,
    isEnrollingVoiceprint: Boolean = false,
    missingPermissionsCount: Int = 0,
    onOpenSettings: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenVisionGallery: () -> Unit,
    onStartVoice: () -> Unit,
    onTogglePower: () -> Unit,
    onSendText: (String) -> Unit,
    onOpenAdvancedControls: () -> Unit,
    onOpenSystemAccess: () -> Unit,
    onOpenToolsHub: () -> Unit,
    onOpenWebsiteBuilder: () -> Unit,
    onOpenNotificationReader: () -> Unit,
    onOpenAccessibilityPanel: () -> Unit,
    onToggleFloatingOrb: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleScreenShare: () -> Unit = {},
    onAnalyzeSharedScreen: () -> Unit = {},
    onStartHoldEnroll: () -> Unit = {},
    onFinishHoldEnroll: () -> Unit = {},
    onCancelHoldEnroll: () -> Unit = {},
    onOpenCodingStudio: () -> Unit = onOpenToolsHub
) {
    val palette = LocalJarvisPalette.current
    var commandInput by remember { mutableStateOf("") }
    var isVoiceMenuExpanded by remember { mutableStateOf(false) }

    RoboticHudBackground(
        modifier = Modifier
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .align(Alignment.Center)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // TOP STATUS PANEL
            TopStatusPanel(
                settings = settings,
                telemetry = telemetry,
                orbState = orbState,
                isWakeRunning = isWakeServiceRunning,
                onOpenSettings = onOpenSettings
            )

            Spacer(modifier = Modifier.height(6.dp))

            // CENTER CONTENT: Arc 3D vs Cyber HUD
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val isWide = maxWidth >= 600.dp
                if (settings.homeStyle == HomeScreenStyle.ARC_3D) {
                    Arc3DCenterContent(
                        settings = settings,
                        orbState = orbState,
                        audioAmplitude = audioAmplitude,
                        partialTranscript = partialTranscript,
                        streamingReply = streamingReply,
                        messages = messages,
                        isWide = isWide,
                        isGeminiConfigured = isGeminiConfigured,
                        onOrbClick = onStartVoice
                    )
                } else {
                    CyberHudCenterContent(
                        settings = settings,
                        telemetry = telemetry,
                        orbState = orbState,
                        audioAmplitude = audioAmplitude,
                        partialTranscript = partialTranscript,
                        streamingReply = streamingReply,
                        messages = messages,
                        isGeminiConfigured = isGeminiConfigured,
                        onOrbClick = onStartVoice,
                        onOpenToolsHub = onOpenToolsHub,
                        onOpenCodingStudio = onOpenCodingStudio,
                        onOpenSystemAccess = onOpenSystemAccess
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // QUICK VOICE ENROLLMENT & STUDIO STRIP
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HoldToEnrollWakeButton(
                    voiceprintCount = wakeVoiceprintCount,
                    isEnrolling = isEnrollingVoiceprint,
                    onPressStart = onStartHoldEnroll,
                    onPressRelease = onFinishHoldEnroll,
                    onCancel = onCancelHoldEnroll,
                    modifier = Modifier.widthIn(min = 215.dp)
                )

                Surface(
                    onClick = onOpenCodingStudio,
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("home_coding_studio_chip"),
                    shape = RoundedCornerShape(14.dp),
                    color = palette.secondary.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, palette.secondary.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Code,
                            contentDescription = "Coding Studio",
                            tint = palette.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Coding Studio",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    onClick = onToggleScreenShare,
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("home_screen_share_chip"),
                    shape = RoundedCornerShape(14.dp),
                    color = if (isScreenSharing) palette.success.copy(alpha = 0.22f) else palette.primary.copy(alpha = 0.14f),
                    border = BorderStroke(
                        1.dp,
                        if (isScreenSharing) palette.success else palette.primary.copy(alpha = 0.55f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isScreenSharing) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare,
                            contentDescription = if (isScreenSharing) "Stop screen share" else "Share screen with JARVIS",
                            tint = if (isScreenSharing) palette.success else palette.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isScreenSharing) "Sharing ON" else "Share Screen",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (isScreenSharing) {
                    Surface(
                        onClick = onAnalyzeSharedScreen,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("home_scan_screen_chip"),
                        shape = RoundedCornerShape(14.dp),
                        color = palette.tertiary.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, palette.tertiary.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DocumentScanner,
                                contentDescription = "Scan shared screen now",
                                tint = palette.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Scan Screen",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (missingPermissionsCount > 0) {
                    Surface(
                        onClick = onOpenSystemAccess,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("home_permissions_alert_chip"),
                        shape = RoundedCornerShape(14.dp),
                        color = palette.warning.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = "Grant permissions",
                                tint = palette.warning,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Permissions ($missingPermissionsCount)",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.warning,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // TEXT COMMAND INPUT BAR
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_command_input"),
                    placeholder = {
                        Text(
                            text = "Speak \"Hello JARVIS\" or type a command...",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (commandInput.isNotBlank()) {
                                onSendText(commandInput)
                                commandInput = ""
                            }
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.primary,
                        unfocusedBorderColor = palette.glassBorder,
                        focusedContainerColor = palette.glassSurface,
                        unfocusedContainerColor = palette.glassSurface,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary
                    )
                )
                Surface(
                    onClick = {
                        if (commandInput.isNotBlank()) {
                            onSendText(commandInput)
                            commandInput = ""
                        }
                    },
                    modifier = Modifier
                        .size(50.dp)
                        .testTag("home_send_button"),
                    shape = CircleShape,
                    color = palette.primary.copy(alpha = 0.22f),
                    border = BorderStroke(1.2.dp, palette.primary)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send command",
                            tint = palette.primary
                        )
                    }
                }
            }

            // EXPANDABLE VOICE & CONTROL MENU
            AnimatedVisibility(
                visible = isVoiceMenuExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                ExpandableControlDeck(
                    isFloatingOrbRunning = isFloatingOrbRunning,
                    isWakeWordEnabled = settings.wakeWordEnabled,
                    isScreenSharing = isScreenSharing,
                    onOpenAdvancedControls = onOpenAdvancedControls,
                    onOpenToolsHub = onOpenToolsHub,
                    onOpenSystemAccess = onOpenSystemAccess,
                    onOpenWebsiteBuilder = onOpenWebsiteBuilder,
                    onOpenCodingStudio = onOpenCodingStudio,
                    onOpenNotificationReader = onOpenNotificationReader,
                    onOpenAccessibilityPanel = onOpenAccessibilityPanel,
                    onOpenCamera = onOpenCamera,
                    onToggleFloatingOrb = onToggleFloatingOrb,
                    onToggleWakeWord = { onToggleWakeWord(!settings.wakeWordEnabled) },
                    onToggleScreenShare = onToggleScreenShare,
                    onAnalyzeSharedScreen = onAnalyzeSharedScreen
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // BOTTOM CONTROL BAR
            BottomActionDock(
                orbState = orbState,
                isMenuExpanded = isVoiceMenuExpanded,
                onOpenCamera = onOpenCamera,
                onOpenVision = onOpenVisionGallery,
                onMicClick = onStartVoice,
                onPowerClick = onTogglePower,
                onToggleMenu = { isVoiceMenuExpanded = !isVoiceMenuExpanded }
            )
        }
    }
}

@Composable
private fun TopStatusPanel(
    settings: JarvisSettings,
    telemetry: DeviceTelemetry,
    orbState: OrbState,
    isWakeRunning: Boolean,
    onOpenSettings: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    JarvisGlassCard(chamfered = true, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.jarvis_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.primary
                    )
                    if (isWakeRunning || orbState == OrbState.LISTENING) {
                        LiveSensorStatusPill(
                            label = if (orbState == OrbState.LISTENING) "MIC LIVE" else "WAKE ON",
                            activeColor = palette.success
                        )
                    }
                    LiveSensorStatusPill(
                        label = settings.aiProvider.badge,
                        activeColor = palette.primary
                    )
                }
                Text(
                    text = "${stringResource(R.string.jarvis_subtitle)} • ${orbState.label} • ${settings.userName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("settings_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.cd_settings),
                    tint = palette.primary
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TelemetryBadge(
                icon = if (telemetry.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                label = "${telemetry.batteryPercent}%",
                tint = if (telemetry.batteryPercent > 20) palette.success else palette.error
            )
            TelemetryBadge(
                icon = Icons.Rounded.Memory,
                label = "RAM ${telemetry.ramUsedPercent}%",
                tint = palette.primary
            )
            TelemetryBadge(
                icon = if (telemetry.isNetworkConnected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                label = telemetry.networkLabel,
                tint = if (telemetry.isNetworkConnected) palette.tertiary else palette.warning
            )
            Text(
                text = telemetry.currentTime,
                style = MaterialTheme.typography.labelMedium,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun TelemetryBadge(icon: ImageVector, label: String, tint: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LocalJarvisPalette.current.textPrimary
        )
    }
}

@Composable
private fun Arc3DCenterContent(
    settings: JarvisSettings,
    orbState: OrbState,
    audioAmplitude: Float,
    partialTranscript: String,
    streamingReply: String,
    messages: List<ChatMessage>,
    isWide: Boolean,
    isGeminiConfigured: Boolean,
    onOrbClick: () -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, streamingReply) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    if (isWide) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                HolographicOrbRenderer(
                    orbState = orbState,
                    audioLevel = audioAmplitude,
                    lowPowerMode = settings.lowPowerOrbMode,
                    onClick = onOrbClick,
                    modifier = Modifier.size(250.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                VoiceFlowVisualizer(
                    orbState = orbState,
                    audioAmplitude = audioAmplitude,
                    partialTranscript = partialTranscript,
                    activeProviderLabel = settings.aiProvider.displayName
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GeminiApiStatusBanner(
                    isKeyConfigured = isGeminiConfigured,
                    providerLabel = settings.aiProvider.displayName
                )
                ConversationFeedCard(
                    messages = messages,
                    partialTranscript = partialTranscript,
                    streamingReply = streamingReply,
                    listState = listState,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GeminiApiStatusBanner(
                isKeyConfigured = isGeminiConfigured,
                providerLabel = settings.aiProvider.displayName
            )
            Box(
                modifier = Modifier
                    .weight(1.05f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                HolographicOrbRenderer(
                    orbState = orbState,
                    audioLevel = audioAmplitude,
                    lowPowerMode = settings.lowPowerOrbMode,
                    onClick = onOrbClick,
                    modifier = Modifier.size(205.dp)
                )
            }
            VoiceFlowVisualizer(
                orbState = orbState,
                audioAmplitude = audioAmplitude,
                partialTranscript = partialTranscript,
                activeProviderLabel = settings.aiProvider.displayName
            )
            ConversationFeedCard(
                messages = messages,
                partialTranscript = partialTranscript,
                streamingReply = streamingReply,
                listState = listState,
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxWidth()
            )
        }
    }
}

@Composable
private fun CyberHudCenterContent(
    settings: JarvisSettings,
    telemetry: DeviceTelemetry,
    orbState: OrbState,
    audioAmplitude: Float,
    partialTranscript: String,
    streamingReply: String,
    messages: List<ChatMessage>,
    isGeminiConfigured: Boolean,
    onOrbClick: () -> Unit,
    onOpenToolsHub: () -> Unit,
    onOpenCodingStudio: () -> Unit,
    onOpenSystemAccess: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 2.dp)
    ) {
        item {
            GeminiApiStatusBanner(
                isKeyConfigured = isGeminiConfigured,
                providerLabel = settings.aiProvider.displayName
            )
        }

        item {
            VoiceFlowVisualizer(
                orbState = orbState,
                audioAmplitude = audioAmplitude,
                partialTranscript = partialTranscript,
                activeProviderLabel = settings.aiProvider.displayName
            )
        }

        item {
            JarvisGlassCard(chamfered = true, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    HolographicOrbRenderer(
                        orbState = orbState,
                        audioLevel = audioAmplitude,
                        lowPowerMode = settings.lowPowerOrbMode,
                        onClick = onOrbClick,
                        modifier = Modifier.size(108.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "CYBER HUD • ${settings.personality.displayName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.primary
                        )
                        Text(
                            text = "RAM ${telemetry.ramUsedGb}/${telemetry.ramTotalGb}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary
                        )
                        LinearProgressIndicator(
                            progress = { telemetry.ramUsedPercent / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = palette.primary,
                            trackColor = palette.backgroundDeep
                        )
                        Text(
                            text = "Free: ${telemetry.storageFreeGb} • ${telemetry.currentDate}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HudShortcutCard(
                    title = "Tools Hub",
                    subtitle = "All Controls",
                    icon = Icons.Rounded.Apps,
                    onClick = onOpenToolsHub,
                    modifier = Modifier.weight(1f)
                )
                HudShortcutCard(
                    title = "Code Studio",
                    subtitle = "Voice Apps",
                    icon = Icons.Rounded.Code,
                    onClick = onOpenCodingStudio,
                    modifier = Modifier.weight(1f)
                )
                HudShortcutCard(
                    title = "Access",
                    subtitle = "Permissions",
                    icon = Icons.Rounded.Security,
                    onClick = onOpenSystemAccess,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            ConversationFeedCard(
                messages = messages,
                partialTranscript = partialTranscript,
                streamingReply = streamingReply,
                listState = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            )
        }
    }
}

@Composable
private fun HudShortcutCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    JarvisGlassCard(
        chamfered = true,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Icon(imageVector = icon, contentDescription = title, tint = palette.primary)
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
    }
}

@Composable
private fun ConversationFeedCard(
    messages: List<ChatMessage>,
    partialTranscript: String,
    streamingReply: String,
    listState: androidx.compose.foundation.lazy.LazyListState,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    JarvisGlassCard(modifier = modifier) {
        if (messages.isEmpty() && partialTranscript.isBlank() && streamingReply.isBlank()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Say \"Hello JARVIS\" or tap Mic.\nTry: \"YouTube এ লofi গান খুঁজো\", \"কল করো Rahul\", \"Silent mode on\", or \"কোডিং পেজ ওপেন করো\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    ChatBubbleItem(msg)
                }
                if (partialTranscript.isNotBlank()) {
                    item {
                        Text(
                            text = "Listening: \"$partialTranscript\"",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.primary
                        )
                    }
                }
                if (streamingReply.isNotBlank()) {
                    item {
                        ChatBubbleItem(
                            ChatMessage(
                                isUser = false,
                                text = streamingReply,
                                isPreviewAi = true,
                                actionNote = "Streaming"
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleItem(msg: ChatMessage) {
    val palette = LocalJarvisPalette.current
    val bg = if (msg.isUser) {
        palette.secondary.copy(alpha = 0.24f)
    } else {
        palette.backgroundDeep.copy(alpha = 0.72f)
    }
    val border = if (msg.isUser) palette.secondary else palette.glassBorder
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, border.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (msg.isUser) "YOU" else "JARVIS",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (msg.isUser) palette.tertiary else palette.primary,
                    fontWeight = FontWeight.Bold
                )
                msg.actionNote?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = msg.text,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary
            )
        }
    }
}

@Composable
private fun ExpandableControlDeck(
    isFloatingOrbRunning: Boolean,
    isWakeWordEnabled: Boolean,
    isScreenSharing: Boolean,
    onOpenAdvancedControls: () -> Unit,
    onOpenToolsHub: () -> Unit,
    onOpenSystemAccess: () -> Unit,
    onOpenWebsiteBuilder: () -> Unit,
    onOpenCodingStudio: () -> Unit,
    onOpenNotificationReader: () -> Unit,
    onOpenAccessibilityPanel: () -> Unit,
    onOpenCamera: () -> Unit,
    onToggleFloatingOrb: () -> Unit,
    onToggleWakeWord: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onAnalyzeSharedScreen: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    JarvisGlassCard(
        chamfered = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag("expandable_control_deck")
    ) {
        Text(
            text = "COMMAND & SYSTEM MODULES",
            style = MaterialTheme.typography.labelMedium,
            color = palette.primary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DeckChip(
                label = "Advanced",
                icon = Icons.Rounded.Tune,
                onClick = onOpenAdvancedControls,
                modifier = Modifier.weight(1f)
            )
            DeckChip(
                label = "Tools Hub",
                icon = Icons.Rounded.Apps,
                onClick = onOpenToolsHub,
                modifier = Modifier.weight(1f)
            )
            DeckChip(
                label = "Permissions",
                icon = Icons.Rounded.Security,
                onClick = onOpenSystemAccess,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DeckChip(
                label = if (isFloatingOrbRunning) "HUD: ON" else "Float HUD",
                icon = Icons.Rounded.BubbleChart,
                highlighted = isFloatingOrbRunning,
                onClick = onToggleFloatingOrb,
                modifier = Modifier.weight(1f)
            )
            DeckChip(
                label = if (isWakeWordEnabled) "Wake: ON" else "Wake: OFF",
                icon = Icons.Rounded.Mic,
                highlighted = isWakeWordEnabled,
                onClick = onToggleWakeWord,
                modifier = Modifier.weight(1f)
            )
            DeckChip(
                label = "Code Studio",
                icon = Icons.Rounded.Code,
                onClick = onOpenCodingStudio,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DeckChip(
                label = "Web Builder",
                icon = Icons.Rounded.Web,
                onClick = onOpenWebsiteBuilder,
                modifier = Modifier.weight(1f)
            )
            DeckChip(
                label = "Notif Reader",
                icon = Icons.Rounded.NotificationsActive,
                onClick = onOpenNotificationReader,
                modifier = Modifier.weight(1f)
            )
            DeckChip(
                label = "Automation",
                icon = Icons.Rounded.AccessibilityNew,
                onClick = onOpenAccessibilityPanel,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DeckChip(
                label = if (isScreenSharing) "Sharing ON" else "Screen Share",
                icon = if (isScreenSharing) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare,
                highlighted = isScreenSharing,
                onClick = onToggleScreenShare,
                modifier = Modifier.weight(1f)
            )
            DeckChip(
                label = "Scan Screen",
                icon = Icons.Rounded.DocumentScanner,
                highlighted = isScreenSharing,
                onClick = onAnalyzeSharedScreen,
                modifier = Modifier.weight(1f)
            )
            DeckChip(
                label = "Camera HUD",
                icon = Icons.Rounded.CameraAlt,
                onClick = onOpenCamera,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DeckChip(
    label: String,
    icon: ImageVector,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    Surface(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) palette.primary.copy(alpha = 0.22f) else palette.backgroundDeep.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, if (highlighted) palette.primary else palette.glassBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) palette.primary else palette.textPrimary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BottomActionDock(
    orbState: OrbState,
    isMenuExpanded: Boolean,
    onOpenCamera: () -> Unit,
    onOpenVision: () -> Unit,
    onMicClick: () -> Unit,
    onPowerClick: () -> Unit,
    onToggleMenu: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    JarvisGlassCard(chamfered = true, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DockIconButton(
                icon = Icons.Rounded.CameraAlt,
                label = "Camera",
                testTag = "home_camera_button",
                contentDescription = stringResource(R.string.cd_camera),
                onClick = onOpenCamera
            )
            DockIconButton(
                icon = Icons.Rounded.RemoveRedEye,
                label = "Vision",
                testTag = "home_vision_button",
                contentDescription = stringResource(R.string.cd_vision),
                onClick = onOpenVision
            )

            FloatingActionButton(
                onClick = onMicClick,
                modifier = Modifier
                    .size(58.dp)
                    .testTag("home_mic_button"),
                shape = CircleShape,
                containerColor = if (orbState == OrbState.LISTENING) palette.success else palette.primary,
                contentColor = palette.backgroundDeep,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = stringResource(R.string.cd_mic),
                    modifier = Modifier.size(28.dp)
                )
            }

            DockIconButton(
                icon = Icons.Rounded.PowerSettingsNew,
                label = if (orbState == OrbState.IDLE || orbState == OrbState.WAKE_WORD) "Active" else "Stop",
                testTag = "home_power_button",
                contentDescription = stringResource(R.string.cd_power),
                tint = if (orbState == OrbState.SPEAKING || orbState == OrbState.LISTENING) palette.error else palette.primary,
                onClick = onPowerClick
            )
            DockIconButton(
                icon = if (isMenuExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                label = "Controls",
                testTag = "home_expand_menu_button",
                contentDescription = stringResource(R.string.cd_menu),
                onClick = onToggleMenu
            )
        }
    }
}

@Composable
private fun DockIconButton(
    icon: ImageVector,
    label: String,
    testTag: String,
    contentDescription: String,
    tint: Color = LocalJarvisPalette.current.primary,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary
        )
    }
}
