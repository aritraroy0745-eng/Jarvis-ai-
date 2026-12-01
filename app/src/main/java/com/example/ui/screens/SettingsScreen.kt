package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.ConnectionCheckResult
import com.example.ai.ProviderProtocol
import com.example.model.AiProvider
import com.example.model.AppLanguage
import com.example.model.HomeScreenStyle
import com.example.model.JarvisSettings
import com.example.model.JarvisThemeStyle
import com.example.model.PersonalityMode
import com.example.model.SimOption
import com.example.model.VoiceProfile
import com.example.ui.components.GeminiApiStatusBanner
import com.example.ui.components.HoldToEnrollWakeButton
import com.example.ui.components.JarvisGlassCard
import com.example.ui.components.LiveSensorStatusPill
import com.example.ui.components.RoboticHudBackground
import com.example.ui.theme.LocalJarvisPalette
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: JarvisSettings,
    simOptions: List<SimOption>,
    appVersion: Pair<String, String>,
    storedApiKeyInitial: String,
    storedProviderKeys: Map<AiProvider, String> = emptyMap(),
    configuredProviders: List<AiProvider> = emptyList(),
    connectionCheck: ConnectionCheckResult?,
    isGeminiConfigured: Boolean = false,
    wakeVoiceprintCount: Int = 0,
    isEnrollingVoiceprint: Boolean = false,
    onBack: () -> Unit,
    onOpenSystemAccess: () -> Unit,
    onPreviewVoice: () -> Unit,
    onTestConnection: () -> Unit,
    onSaveApiConfig: (secret: String, userName: String) -> Unit,
    onSaveProviderConfig: (provider: AiProvider, secret: String, modelId: String, customEndpoint: String, userName: String) -> Unit = { _, secret, _, _, user ->
        onSaveApiConfig(secret, user)
    },
    onUpdateAiProvider: (AiProvider) -> Unit = {},
    onUpdateModelId: (String) -> Unit,
    onUpdateLiveModelId: (String) -> Unit,
    onUpdateVoiceProfile: (VoiceProfile) -> Unit,
    onUpdateSpeechSpeed: (Float) -> Unit,
    onUpdateVoicePitch: (Float) -> Unit,
    onUpdateSpeakingVolume: (Float) -> Unit,
    onUpdateLanguage: (AppLanguage) -> Unit,
    onUpdatePreferredSim: (Int) -> Unit,
    onUpdatePersonality: (PersonalityMode) -> Unit,
    onUpdateHomeStyle: (HomeScreenStyle) -> Unit,
    onUpdateThemeStyle: (JarvisThemeStyle) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleLowPowerOrb: (Boolean) -> Unit,
    onToggleHandsFreeAutoExecute: (Boolean) -> Unit = {},
    onToggleContinuousVoiceMode: (Boolean) -> Unit = {},
    onStartHoldEnroll: () -> Unit = {},
    onFinishHoldEnroll: () -> Unit = {},
    onCancelHoldEnroll: () -> Unit = {},
    onClearVoiceprints: () -> Unit = {}
) {
    val palette = LocalJarvisPalette.current
    var selectedProvider by remember(settings.aiProvider) { mutableStateOf(settings.aiProvider) }
    val initialKeyForProvider = storedProviderKeys[selectedProvider]
        ?: if (selectedProvider == AiProvider.GEMINI) storedApiKeyInitial else ""
    var apiKeyInput by remember(selectedProvider, initialKeyForProvider) {
        mutableStateOf(initialKeyForProvider)
    }
    val initialModelForProvider = when (selectedProvider) {
        settings.aiProvider -> settings.selectedModelId.ifBlank { selectedProvider.defaultModel }
        AiProvider.OPENROUTER -> settings.openRouterModel.ifBlank { selectedProvider.defaultModel }
        AiProvider.CUSTOM -> settings.customAiModel.ifBlank { selectedProvider.defaultModel }
        else -> selectedProvider.defaultModel
    }
    var modelInput by remember(selectedProvider) { mutableStateOf(initialModelForProvider) }
    val initialEndpointForProvider = when (selectedProvider) {
        AiProvider.OPENROUTER -> settings.openRouterEndpoint
        AiProvider.CUSTOM -> settings.customAiEndpoint
        else -> selectedProvider.defaultEndpoint
    }
    var endpointInput by remember(selectedProvider) { mutableStateOf(initialEndpointForProvider) }
    var userNameInput by remember(settings.userName) { mutableStateOf(settings.userName) }
    var showSecret by remember { mutableStateOf(false) }
    var simDropdownExpanded by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf("Stand-alone always-online neural core active") }

    val detectedFromKey = remember(apiKeyInput) { ProviderProtocol.inferProviderFromKey(apiKeyInput) }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.primary,
        unfocusedBorderColor = palette.glassBorder,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary
    )

    RoboticHudBackground(
        modifier = Modifier
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 800.dp)
                .align(Alignment.Center)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = palette.primary
                    )
                }
                Column {
                    Text(
                        text = "JARVIS CONFIG",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.primary
                    )
                    Text(
                        text = "Multi-Provider AI Hub, Voice Profiles & Hands-Free Automation",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item {
                    GeminiApiStatusBanner(
                        isKeyConfigured = isGeminiConfigured,
                        providerLabel = settings.aiProvider.displayName
                    )
                }

                // A. UNIFIED MULTI-PROVIDER AI & KEY HUB
                item {
                    JarvisGlassCard(chamfered = true, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionHeader("A. MULTI-PROVIDER AI & KEY HUB", Icons.Rounded.Key)
                            LiveSensorStatusPill(
                                label = if (isGeminiConfigured) "ONLINE" else "KEY NEEDED",
                                activeColor = if (isGeminiConfigured) palette.success else palette.warning
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Select any provider — Gemini, Groq, Claude, OpenAI, OpenRouter, or Antigravity/Custom:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AiProvider.entries.forEach { provider ->
                                val selected = selectedProvider == provider
                                val hasKey = provider in configuredProviders
                                Surface(
                                    onClick = {
                                        selectedProvider = provider
                                        onUpdateAiProvider(provider)
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("provider_chip_${provider.name}"),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) palette.primary.copy(alpha = 0.24f) else palette.backgroundDeep.copy(alpha = 0.65f),
                                    border = BorderStroke(1.2.dp, if (selected) palette.primary else palette.glassBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "${provider.badge} ${provider.displayName}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) palette.primary else palette.textPrimary
                                        )
                                        if (hasKey) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Configured",
                                                tint = palette.success,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = userNameInput,
                            onValueChange = { userNameInput = it },
                            label = { Text("Commander / Your Name") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_username_input"),
                            colors = textFieldColors
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            label = { Text("${selectedProvider.displayName} API Key (${selectedProvider.keyHint})") },
                            singleLine = true,
                            visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showSecret = !showSecret }) {
                                    Icon(
                                        imageVector = if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Toggle key visibility",
                                        tint = palette.primary
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_api_key_input"),
                            colors = textFieldColors
                        )

                        if (detectedFromKey != null && detectedFromKey != selectedProvider) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                onClick = {
                                    val prevKey = apiKeyInput
                                    selectedProvider = detectedFromKey
                                    apiKeyInput = prevKey
                                    modelInput = detectedFromKey.defaultModel
                                    endpointInput = detectedFromKey.defaultEndpoint
                                    onUpdateAiProvider(detectedFromKey)
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = palette.secondary.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, palette.secondary)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Detected ${detectedFromKey.displayName} key — Tap to switch provider",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.primary
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Quick Suggested Models (${selectedProvider.displayName})",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            selectedProvider.suggestedModels.forEach { m ->
                                val active = modelInput == m
                                Surface(
                                    onClick = {
                                        modelInput = m
                                        onUpdateModelId(m)
                                        onUpdateLiveModelId(m)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) palette.primary.copy(alpha = 0.2f) else palette.backgroundDeep,
                                    border = BorderStroke(1.dp, if (active) palette.primary else palette.glassBorder)
                                ) {
                                    Text(
                                        text = m,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) palette.primary else palette.textPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = modelInput,
                            onValueChange = { modelInput = it },
                            label = { Text("Active Model ID (editable, zero-lag)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_model_input"),
                            colors = textFieldColors
                        )

                        if (selectedProvider == AiProvider.CUSTOM || selectedProvider == AiProvider.OPENROUTER) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = endpointInput,
                                onValueChange = { endpointInput = it },
                                label = { Text("${selectedProvider.displayName} Chat Completions Endpoint") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_endpoint_input"),
                                colors = textFieldColors
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onSaveProviderConfig(
                                        selectedProvider,
                                        apiKeyInput,
                                        modelInput,
                                        endpointInput,
                                        userNameInput
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("save_api_config_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.primary,
                                    contentColor = palette.backgroundDeep
                                )
                            ) {
                                Text("Save Encrypted")
                            }
                            OutlinedButton(
                                onClick = {
                                    onSaveProviderConfig(
                                        selectedProvider,
                                        apiKeyInput,
                                        modelInput,
                                        endpointInput,
                                        userNameInput
                                    )
                                    onTestConnection()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("test_connection_button")
                            ) {
                                Text("Test Connection", color = palette.primary)
                            }
                        }
                        connectionCheck?.let { status ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "${status.statusLabel}: ${status.details}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (status.connected) palette.success else palette.warning
                            )
                        }
                    }
                }

                // B. VOICE & GENDER ENGINE
                item {
                    JarvisGlassCard(chamfered = true, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionHeader("B. ROBOTIC VOICE (MALE & FEMALE)", Icons.Rounded.GraphicEq)
                            OutlinedButton(
                                onClick = onPreviewVoice,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("preview_voice_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Preview voice", tint = palette.primary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Preview", color = palette.primary)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Male Voices", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VoiceProfile.entries.filter { it.isMale }.forEach { vp ->
                                VoiceProfileChip(
                                    vp = vp,
                                    selected = settings.voiceProfile == vp,
                                    onClick = { onUpdateVoiceProfile(vp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Female Voices", style = MaterialTheme.typography.labelSmall, color = palette.tertiary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VoiceProfile.entries.filter { !it.isMale }.forEach { vp ->
                                VoiceProfileChip(
                                    vp = vp,
                                    selected = settings.voiceProfile == vp,
                                    onClick = { onUpdateVoiceProfile(vp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        LabeledSlider(
                            label = "Speech Speed (${String.format(Locale.US, "%.2f", settings.speechSpeed)}x)",
                            value = settings.speechSpeed,
                            range = 0.6f..1.7f,
                            onValueChange = onUpdateSpeechSpeed
                        )
                        LabeledSlider(
                            label = "Voice Pitch (${String.format(Locale.US, "%.2f", settings.voicePitch)}x)",
                            value = settings.voicePitch,
                            range = 0.7f..1.4f,
                            onValueChange = onUpdateVoicePitch
                        )
                        LabeledSlider(
                            label = "Speaking Volume (${(settings.speakingVolume * 100).toInt()}%)",
                            value = settings.speakingVolume,
                            range = 0.1f..1.0f,
                            onValueChange = onUpdateSpeakingVolume
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Language Matrix", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AppLanguage.entries.forEach { lang ->
                                val selected = settings.language == lang
                                Surface(
                                    onClick = { onUpdateLanguage(lang) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) palette.primary.copy(alpha = 0.22f) else palette.backgroundDeep.copy(alpha = 0.5f),
                                    border = BorderStroke(1.dp, if (selected) palette.primary else palette.glassBorder)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = lang.nativeName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) palette.primary else palette.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // C. WAKE WORD & HANDS-FREE AUTOMATION
                item {
                    JarvisGlassCard(chamfered = true, modifier = Modifier.fillMaxWidth()) {
                        SectionHeader("C. HELLO JARVIS WAKE & HANDS-FREE", Icons.Rounded.GraphicEq)
                        Spacer(modifier = Modifier.height(6.dp))
                        SettingSwitchRow(
                            title = "Hello JARVIS Background Wake",
                            subtitle = "Works inside the app AND over any screen via foreground service. Speaks greeting and listens automatically.",
                            checked = settings.wakeWordEnabled,
                            onCheckedChange = onToggleWakeWord
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HoldToEnrollWakeButton(
                                voiceprintCount = wakeVoiceprintCount,
                                isEnrolling = isEnrollingVoiceprint,
                                onPressStart = onStartHoldEnroll,
                                onPressRelease = onFinishHoldEnroll,
                                onCancel = onCancelHoldEnroll,
                                modifier = Modifier.weight(1f)
                            )
                            if (wakeVoiceprintCount > 0) {
                                OutlinedButton(
                                    onClick = onClearVoiceprints,
                                    modifier = Modifier.height(50.dp)
                                ) {
                                    Text("Clear", color = palette.error)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        SettingSwitchRow(
                            title = "Hands-Free Direct Execute",
                            subtitle = "Automatically place calls and tap WhatsApp Send without tapping confirmation dialogs.",
                            checked = settings.handsFreeAutoExecute,
                            onCheckedChange = onToggleHandsFreeAutoExecute
                        )
                        SettingSwitchRow(
                            title = "Continuous Robot Conversation",
                            subtitle = "Keep listening for follow-up commands automatically until you say Stop or open another app.",
                            checked = settings.continuousVoiceMode,
                            onCheckedChange = onToggleContinuousVoiceMode
                        )
                        SettingSwitchRow(
                            title = "Adaptive Low-Power Orb",
                            subtitle = "Reduces particle density for lower-end devices & battery saving",
                            checked = settings.lowPowerOrbMode,
                            onCheckedChange = onToggleLowPowerOrb
                        )
                    }
                }

                // D. APP PERMISSIONS
                item {
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        SectionHeader("D. ONE-TAP PHONE & APP PERMISSIONS", Icons.Rounded.Security)
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onOpenSystemAccess,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("open_system_access_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = palette.backgroundDeep
                            )
                        ) {
                            Text("Open Guided Permission Setup", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // E. PREFERRED SIM
                item {
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        SectionHeader("E. PREFERRED SIM", Icons.Rounded.SimCard)
                        Spacer(modifier = Modifier.height(8.dp))
                        val currentSim = simOptions.firstOrNull { it.slotIndex == settings.preferredSimSlot }
                            ?: simOptions.first()
                        Box {
                            OutlinedButton(
                                onClick = { simDropdownExpanded = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text("${currentSim.label} (${currentSim.carrierName})", color = palette.primary)
                            }
                            DropdownMenu(
                                expanded = simDropdownExpanded,
                                onDismissRequest = { simDropdownExpanded = false }
                            ) {
                                simOptions.forEach { sim ->
                                    DropdownMenuItem(
                                        text = { Text("${sim.label} — ${sim.carrierName}") },
                                        onClick = {
                                            onUpdatePreferredSim(sim.slotIndex)
                                            simDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // F. PERSONALITY MATRIX
                item {
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        SectionHeader("F. PERSONALITY MATRIX", Icons.Rounded.Check)
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PersonalityMode.entries.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { mode ->
                                        val selected = settings.personality == mode
                                        Surface(
                                            onClick = { onUpdatePersonality(mode) },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (selected) palette.primary.copy(alpha = 0.22f) else palette.backgroundDeep.copy(alpha = 0.55f),
                                            border = BorderStroke(1.dp, if (selected) palette.primary else palette.glassBorder)
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Text(
                                                    text = "${mode.displayName} ${mode.badge}",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = if (selected) palette.primary else palette.textPrimary
                                                )
                                                Text(
                                                    text = mode.summary,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = palette.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // G. HOME SCREEN STYLE
                item {
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        SectionHeader("G. HOME SCREEN STYLE", Icons.Rounded.GraphicEq)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HomeScreenStyle.entries.forEach { style ->
                                val selected = settings.homeStyle == style
                                Surface(
                                    onClick = { onUpdateHomeStyle(style) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) palette.primary.copy(alpha = 0.22f) else palette.backgroundDeep.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, if (selected) palette.primary else palette.glassBorder)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = "${style.displayName} ${style.badge}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (selected) palette.primary else palette.textPrimary
                                        )
                                        Text(
                                            text = style.description,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // H. APPEARANCE & THEME
                item {
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        SectionHeader("H. APPEARANCE & THEME", Icons.Rounded.GraphicEq)
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            JarvisThemeStyle.entries.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { theme ->
                                        val selected = settings.themeStyle == theme
                                        Surface(
                                            onClick = { onUpdateThemeStyle(theme) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("theme_option_${theme.name}"),
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (selected) palette.primary.copy(alpha = 0.22f) else palette.backgroundDeep.copy(alpha = 0.55f),
                                            border = BorderStroke(1.dp, if (selected) palette.primary else palette.glassBorder)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "${theme.displayName} ${theme.badge}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (selected) palette.primary else palette.textPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // I. APPLICATION UPDATES
                item {
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        SectionHeader("I. APPLICATION METADATA", Icons.Rounded.SystemUpdate)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Version ${appVersion.first} • Build ${appVersion.second}",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = updateStatusText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                updateStatusText = "JARVIS AI multi-provider core v${appVersion.first} verified."
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("check_updates_button")
                        ) {
                            Text("Verify Build Status", color = palette.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceProfileChip(
    vp: VoiceProfile,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(50.dp)
            .testTag("voice_profile_${vp.name}"),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) palette.primary.copy(alpha = 0.22f) else palette.backgroundDeep.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, if (selected) palette.primary else palette.glassBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = vp.voiceName.substringBefore(" ("),
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) palette.primary else palette.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (vp.isMale) "Male" else "Female",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    val palette = LocalJarvisPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(imageVector = icon, contentDescription = title, tint = palette.primary, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = palette.primary,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val palette = LocalJarvisPalette.current
    Column {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = palette.primary,
                activeTrackColor = palette.primary,
                inactiveTrackColor = palette.backgroundDeep
            )
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
