package com.example.ui.screens

import android.accessibilityservice.AccessibilityService
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.ActionConfirmation
import com.example.service.JarvisAccessibilityService
import com.example.ui.components.ActionConfirmationDialog
import com.example.ui.components.JarvisGlassCard
import com.example.ui.components.LiveSensorStatusPill
import com.example.ui.theme.LocalJarvisPalette

@Composable
fun AccessibilityAutomationScreen(
    masterEnabled: Boolean,
    onToggleMaster: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val isServiceConnected by JarvisAccessibilityService.isConnected.collectAsStateWithLifecycle()
    val activePackage by JarvisAccessibilityService.activePackage.collectAsStateWithLifecycle()
    var visibleTextSnapshot by remember { mutableStateOf<List<String>>(emptyList()) }
    var targetLabel by remember { mutableStateOf("") }
    var textToInject by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf("Automation ready when Android Accessibility is enabled.") }
    var pendingConfirm by remember { mutableStateOf<ActionConfirmation.AccessibilityAction?>(null) }

    pendingConfirm?.let { confirm ->
        ActionConfirmationDialog(
            confirmation = confirm,
            onConfirm = {
                confirm.onConfirm()
                pendingConfirm = null
            },
            onDismiss = { pendingConfirm = null }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(palette.backgroundDeep, palette.backgroundSurface, palette.backgroundDeep)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.Center)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = palette.primary
                        )
                    }
                    Text(
                        text = "ACCESSIBILITY AUTOMATION",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.primary
                    )
                }
                LiveSensorStatusPill(
                    label = if (isServiceConnected) "BOUND" else "DISABLED",
                    activeColor = if (isServiceConnected) palette.success else palette.error
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item {
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Purpose & Consent",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Jarvis Accessibility Automation performs user-initiated taps, scrolling, navigation, and screen text reading after you enable it in Android Accessibility Settings. Sensitive actions always prompt for confirmation and never bypass logins, CAPTCHA, or OS security.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Master Automation Control", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Switch(
                                checked = masterEnabled,
                                onCheckedChange = onToggleMaster,
                                modifier = Modifier.testTag("accessibility_master_switch")
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onOpenAccessibilitySettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = palette.backgroundDeep
                            )
                        ) {
                            Text(if (isServiceConnected) "Manage Android Accessibility Settings" else "Enable in Android Accessibility Settings")
                        }
                    }
                }

                item {
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "AUTOMATION CONTROLS • ${activePackage.ifBlank { "No active window" }}",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(statusMessage, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                enabled = masterEnabled && isServiceConnected,
                                onClick = {
                                    val svc = JarvisAccessibilityService.instance
                                    visibleTextSnapshot = svc?.readVisibleScreenText().orEmpty()
                                    statusMessage = "Captured ${visibleTextSnapshot.size} visible UI labels."
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Read UI Text", color = palette.primary)
                            }
                            OutlinedButton(
                                enabled = masterEnabled && isServiceConnected,
                                onClick = {
                                    val ok = JarvisAccessibilityService.instance?.scrollForward() == true
                                    statusMessage = if (ok) "Scrolled forward" else "No scrollable node active"
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Scroll", color = palette.primary)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                enabled = masterEnabled && isServiceConnected,
                                onClick = {
                                    JarvisAccessibilityService.instance?.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_BACK)
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Back")
                            }
                            OutlinedButton(
                                enabled = masterEnabled && isServiceConnected,
                                onClick = {
                                    JarvisAccessibilityService.instance?.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_HOME)
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Home")
                            }
                            OutlinedButton(
                                enabled = masterEnabled && isServiceConnected,
                                onClick = {
                                    JarvisAccessibilityService.instance?.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_RECENTS)
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Recents")
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = targetLabel,
                            onValueChange = { targetLabel = it },
                            label = { Text("Tap UI Element by Label") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.primary,
                                unfocusedBorderColor = palette.glassBorder,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            enabled = masterEnabled && isServiceConnected && targetLabel.isNotBlank(),
                            onClick = {
                                pendingConfirm = ActionConfirmation.AccessibilityAction(
                                    summary = "Tap visible UI element matching \"$targetLabel\"?"
                                ) {
                                    val ok = JarvisAccessibilityService.instance?.clickNodeByText(targetLabel) == true
                                    statusMessage = if (ok) "Tapped \"$targetLabel\"" else "Element \"$targetLabel\" not found"
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Confirm & Tap Element")
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = textToInject,
                            onValueChange = { textToInject = it },
                            label = { Text("Enter Text into Focused Field") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.primary,
                                unfocusedBorderColor = palette.glassBorder,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            enabled = masterEnabled && isServiceConnected && textToInject.isNotBlank(),
                            onClick = {
                                pendingConfirm = ActionConfirmation.AccessibilityAction(
                                    summary = "Insert text into currently focused input field?"
                                ) {
                                    val ok = JarvisAccessibilityService.instance?.inputTextIntoFocusedField(textToInject) == true
                                    statusMessage = if (ok) "Text inserted" else "No focused editable field found"
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Confirm & Insert Text")
                        }
                    }
                }

                if (visibleTextSnapshot.isNotEmpty()) {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("CAPTURED VISIBLE TEXT", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                            Spacer(modifier = Modifier.height(6.dp))
                            visibleTextSnapshot.forEach { line ->
                                Text("• $line", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}
