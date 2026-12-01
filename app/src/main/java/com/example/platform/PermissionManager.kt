package com.example.platform

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.model.PermissionCategory
import com.example.model.PermissionStatusItem

class PermissionManager(private val context: Context) {

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    fun hasContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun hasPhonePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    fun hasNotificationPostPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

    fun isNotificationListenerEnabled(): Boolean {
        val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
        return enabledPackages.contains(context.packageName)
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val enabled = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        return enabled.any { it.resolveInfo?.serviceInfo?.packageName == context.packageName }
    }

    fun isBatteryUnrestricted(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun canWriteSettings(): Boolean = Settings.System.canWrite(context)

    fun isDefaultAssistant(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                return rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)
            }
        }
        val current = runCatching {
            Settings.Secure.getString(context.contentResolver, "assistant")
        }.getOrNull().orEmpty()
        return current.startsWith("${context.packageName}/")
    }

    fun getAllPermissionStatuses(): List<PermissionStatusItem> {
        val notifGranted = hasNotificationPostPermission()
        val notifListener = isNotificationListenerEnabled()
        return listOf(
            PermissionStatusItem(
                category = PermissionCategory.MICROPHONE,
                isGranted = hasMicPermission(),
                detailText = if (hasMicPermission()) "Granted for voice & wake word" else "Not granted"
            ),
            PermissionStatusItem(
                category = PermissionCategory.CAMERA,
                isGranted = hasCameraPermission(),
                detailText = if (hasCameraPermission()) "Granted for CameraX vision & torch" else "Not granted"
            ),
            PermissionStatusItem(
                category = PermissionCategory.CONTACTS,
                isGranted = hasContactsPermission(),
                detailText = if (hasContactsPermission()) "Granted for contact lookup" else "Not granted"
            ),
            PermissionStatusItem(
                category = PermissionCategory.PHONE_SIM,
                isGranted = hasPhonePermission(),
                detailText = if (hasPhonePermission()) "Granted for calls & SIM detection" else "Not granted"
            ),
            PermissionStatusItem(
                category = PermissionCategory.NOTIFICATIONS,
                isGranted = notifGranted && notifListener,
                detailText = when {
                    notifGranted && notifListener -> "Alerts & Notification Reader active"
                    notifGranted -> "Alerts granted • Reader access optional"
                    else -> "Notification permission required"
                }
            ),
            PermissionStatusItem(
                category = PermissionCategory.ACCESSIBILITY,
                isGranted = isAccessibilityServiceEnabled(),
                detailText = if (isAccessibilityServiceEnabled()) "Service enabled in Settings" else "Disabled in Android Accessibility"
            ),
            PermissionStatusItem(
                category = PermissionCategory.BATTERY,
                isGranted = isBatteryUnrestricted(),
                detailText = if (isBatteryUnrestricted()) "Unrestricted background enabled" else "Battery optimization active"
            ),
            PermissionStatusItem(
                category = PermissionCategory.OVERLAY,
                isGranted = canDrawOverlays(),
                detailText = if (canDrawOverlays()) "Floating orb overlay permitted" else "Overlay permission not granted"
            ),
            PermissionStatusItem(
                category = PermissionCategory.WRITE_SETTINGS,
                isGranted = canWriteSettings(),
                detailText = if (canWriteSettings()) "Brightness adjustment enabled" else "Allow modify system settings for brightness"
            ),
            PermissionStatusItem(
                category = PermissionCategory.DEFAULT_ASSISTANT,
                isGranted = isDefaultAssistant(),
                detailText = if (isDefaultAssistant()) "JARVIS is default digital assistant" else "Tap Settings to set JARVIS as default assistant"
            )
        )
    }

    fun runtimePermissionsToRequest(): List<String> = buildList {
        if (!hasMicPermission()) add(Manifest.permission.RECORD_AUDIO)
        if (!hasCameraPermission()) add(Manifest.permission.CAMERA)
        if (!hasContactsPermission()) {
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.WRITE_CONTACTS)
        }
        if (!hasPhonePermission()) {
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.READ_PHONE_STATE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPostPermission()) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun buildSpecialSettingsIntent(category: PermissionCategory): Intent {
        return when (category) {
            PermissionCategory.ACCESSIBILITY ->
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            PermissionCategory.NOTIFICATIONS ->
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            PermissionCategory.BATTERY ->
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${context.packageName}")
                )
            PermissionCategory.OVERLAY ->
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
            PermissionCategory.WRITE_SETTINGS ->
                Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                )
            PermissionCategory.DEFAULT_ASSISTANT ->
                Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
            else ->
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                )
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    }
}
