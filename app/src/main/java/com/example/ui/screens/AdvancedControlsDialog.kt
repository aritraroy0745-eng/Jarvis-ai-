package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalJarvisPalette

@Composable
fun AdvancedControlsDialog(
    isNotificationReaderActive: Boolean,
    isAccessibilityEnabled: Boolean,
    isFloatingOrbRunning: Boolean,
    onDismiss: () -> Unit,
    onOpenNotificationReader: () -> Unit,
    onOpenWebsiteBuilder: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onToggleFloatingOrb: () -> Unit
) {
    val palette = LocalJarvisPalette.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.backgroundSurface,
        title = {
            Text(
                text = "ADVANCED CONTROLS",
                style = MaterialTheme.typography.titleLarge,
                color = palette.primary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AdvancedControlRow(
                    title = "Notification Reader",
                    subtitle = if (isNotificationReaderActive) "Active • Messaging & WhatsApp reader" else "Configure NotificationListenerService",
                    icon = Icons.Rounded.NotificationsActive,
                    testTag = "adv_notification_reader",
                    onClick = {
                        onDismiss()
                        onOpenNotificationReader()
                    }
                )
                AdvancedControlRow(
                    title = "AI Website Builder",
                    subtitle = "Generate, preview, edit & export HTML/CSS/JS",
                    icon = Icons.Rounded.Web,
                    testTag = "adv_website_builder",
                    onClick = {
                        onDismiss()
                        onOpenWebsiteBuilder()
                    }
                )
                AdvancedControlRow(
                    title = "Accessibility Automation",
                    subtitle = if (isAccessibilityEnabled) "Service connected • Tap, scroll & read UI" else "Optional screen automation controls",
                    icon = Icons.Rounded.AccessibilityNew,
                    testTag = "adv_accessibility",
                    onClick = {
                        onDismiss()
                        onOpenAccessibility()
                    }
                )
                AdvancedControlRow(
                    title = if (isFloatingOrbRunning) "Stop Floating Voice Orb" else "Launch Floating Voice Orb",
                    subtitle = "Draggable holographic overlay above other apps",
                    icon = Icons.Rounded.BubbleChart,
                    testTag = "adv_floating_orb",
                    onClick = {
                        onDismiss()
                        onToggleFloatingOrb()
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = palette.primary)
            }
        }
    )
}

@Composable
private fun AdvancedControlRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.glassSurface,
        border = BorderStroke(1.dp, palette.glassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = title, tint = palette.primary)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            }
        }
    }
}
