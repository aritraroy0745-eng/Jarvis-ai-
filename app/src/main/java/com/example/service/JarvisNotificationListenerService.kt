package com.example.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.data.local.JarvisDatabase
import com.example.data.local.NotificationLogEntity
import com.example.data.local.SettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class IncomingNotifAlert(
    val appLabel: String,
    val title: String,
    val text: String,
    val isSensitiveHidden: Boolean
)

class JarvisNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        if (pkg == packageName) return
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        serviceScope.launch {
            val settings = SettingsDataStore(applicationContext).settingsFlow.first()
            if (!settings.notificationReaderEnabled) return@launch
            if (settings.allowedNotificationPackages.isNotEmpty() &&
                !settings.allowedNotificationPackages.contains(pkg)
            ) {
                return@launch
            }

            val appLabel = runCatching {
                val info = packageManager.getApplicationInfo(pkg, 0)
                packageManager.getApplicationLabel(info).toString()
            }.getOrDefault(pkg.substringAfterLast('.'))

            val db = JarvisDatabase.getInstance(applicationContext)
            db.notificationLogDao().insert(
                NotificationLogEntity(
                    packageName = pkg,
                    appLabel = appLabel,
                    title = title,
                    text = if (settings.privacyMode) "[Hidden in Privacy Mode]" else text
                )
            )
            _incomingAlerts.tryEmit(
                IncomingNotifAlert(
                    appLabel = appLabel,
                    title = title,
                    text = text,
                    isSensitiveHidden = settings.privacyMode
                )
            )
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private val _incomingAlerts = MutableSharedFlow<IncomingNotifAlert>(extraBufferCapacity = 8)
        val incomingAlerts: SharedFlow<IncomingNotifAlert> = _incomingAlerts.asSharedFlow()
    }
}
