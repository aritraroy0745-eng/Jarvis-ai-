package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.JarvisSettings
import com.example.model.NotificationLogItem
import com.example.ui.components.JarvisGlassCard
import com.example.ui.components.LiveSensorStatusPill
import com.example.ui.theme.LocalJarvisPalette

@Composable
fun NotificationReaderScreen(
    settings: JarvisSettings,
    isListenerPermissionGranted: Boolean,
    logs: List<NotificationLogItem>,
    onBack: () -> Unit,
    onOpenListenerSettings: () -> Unit,
    onToggleReaderEnabled: (Boolean) -> Unit,
    onTogglePrivacyMode: (Boolean) -> Unit,
    onTogglePackage: (String) -> Unit,
    onSpeakSummary: () -> Unit,
    onClearLogs: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val supportedApps = listOf(
        "com.whatsapp" to "WhatsApp",
        "com.google.android.apps.messaging" to "Messages (SMS/RCS)",
        "org.telegram.messenger" to "Telegram",
        "com.google.android.gm" to "Gmail"
    )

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
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = palette.primary
                        )
                    }
                    Text(
                        text = "NOTIFICATION READER",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.primary
                    )
                }
                LiveSensorStatusPill(
                    label = if (isListenerPermissionGranted) "OS LINKED" else "ACCESS OFF",
                    activeColor = if (isListenerPermissionGranted) palette.success else palette.error
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                item {
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        if (!isListenerPermissionGranted) {
                            Text(
                                text = "Android requires you to explicitly enable Jarvis in Notification Access settings before incoming alerts can be read.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.warning
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = onOpenListenerSettings,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.primary,
                                    contentColor = palette.backgroundDeep
                                )
                            ) {
                                Text("Open Notification Access Settings")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Speak Incoming Notifications", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Text("Read allowed messaging alerts aloud via TTS", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            }
                            Switch(
                                checked = settings.notificationReaderEnabled,
                                onCheckedChange = onToggleReaderEnabled
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Privacy Mode (Hide Sensitive Body)", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Text("Suppress message bodies aloud & mask stored preview text", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            }
                            Switch(
                                checked = settings.privacyMode,
                                onCheckedChange = onTogglePrivacyMode
                            )
                        }
                    }
                }

                item {
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "MONITORED MESSAGING APPS",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        supportedApps.forEach { (pkg, label) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(label, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                                Switch(
                                    checked = settings.allowedNotificationPackages.contains(pkg),
                                    onCheckedChange = { onTogglePackage(pkg) }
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
                        Button(
                            onClick = onSpeakSummary,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("speak_notifications_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = palette.backgroundDeep
                            )
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Speak summary")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Speak Summary")
                        }
                        OutlinedButton(
                            onClick = onClearLogs,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear logs", tint = palette.error)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clear", color = palette.error)
                        }
                    }
                }

                if (logs.isEmpty()) {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = palette.textSecondary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "No captured notifications yet. Incoming alerts from enabled apps will appear here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(logs, key = { it.id }) { log ->
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "${log.appLabel} • ${log.title}",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = log.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}
