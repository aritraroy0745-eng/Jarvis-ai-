package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.JarvisCoreController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Foreground microphone service hosting a single persistent WakeWordEngine session.
 * Delegates wake activations directly to JarvisCoreController so commands work even when
 * the app is in the background or removed from Recents.
 */
class ForegroundVoiceService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var wakeEngine: WakeWordEngine? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        ensureNotificationChannel()
        wakeEngine = WakeWordEngine(
            context = applicationContext,
            onWakeDetected = { handleWakeTriggered() },
            onMicStateChanged = { micOn -> _isMicActive.value = micOn },
            onStatusError = { msg ->
                _lastError.value = msg
                _isRunning.value = false
                updateNotification(msg)
            }
        )
    }

    @Volatile
    private var userStopped = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                userStopped = true
                cancelScheduledRestart()
                stopWakeEngine()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_FOR_COMMAND -> {
                wakeEngine?.pauseForCommand()
                return START_STICKY
            }
            ACTION_RESUME_STANDBY -> {
                if (_isRunning.value) wakeEngine?.resumeAfterCommand()
                return START_STICKY
            }
        }

        userStopped = false
        val hasMic = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            _isRunning.value = false
            _lastError.value = "Microphone permission required for Hello JARVIS."
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification("Say \"Hello JARVIS\" anytime — robotic core active")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        _lastError.value = null
        _isRunning.value = true
        wakeEngine?.start()
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val hasMic = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!userStopped && _isRunning.value && hasMic) {
            scheduleRestartAlarm()
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun scheduleRestartAlarm() {
        runCatching {
            val am = getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager ?: return
            val pi = buildRestartPendingIntent()
            val triggerAt = System.currentTimeMillis() + 900L
            am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    private fun cancelScheduledRestart() {
        runCatching {
            val am = getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager ?: return
            am.cancel(buildRestartPendingIntent())
        }
    }

    private fun buildRestartPendingIntent(): PendingIntent {
        val restartIntent = Intent(applicationContext, ForegroundVoiceService::class.java)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(applicationContext, 4199, restartIntent, flags)
        } else {
            PendingIntent.getService(applicationContext, 4199, restartIntent, flags)
        }
    }

    private fun handleWakeTriggered() {
        playSingleActivationTone()

        // Core controller speaks "Hello Sir, I'm listening", opens overlay HUD, and runs voice command loop
        // directly from background or foreground without needing UI focus!
        JarvisCoreController.getInstance(applicationContext).handleWakeActivated()

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
            putExtra(EXTRA_WAKE_TRIGGERED, true)
        }
        try {
            startActivity(launchIntent)
        } catch (_: Exception) {
            postWakeFallbackNotification(launchIntent)
        }
    }

    private fun postWakeFallbackNotification(launchIntent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val pending = PendingIntent.getActivity(
            this, 42, launchIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val alert = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("JARVIS Active — Listening")
            .setContentText("Speak your command or tap to open HUD")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        nm.notify(WAKE_PROMPT_NOTIFICATION_ID, alert)
    }

    private fun playSingleActivationTone() {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 65)
            tone.startTone(ToneGenerator.TONE_PROP_ACK, 130)
            handler.postDelayed({ runCatching { tone.release() } }, 200L)
        } catch (_: Exception) {
        }
    }

    private fun stopWakeEngine() {
        _isRunning.value = false
        _isMicActive.value = false
        handler.removeCallbacksAndMessages(null)
        wakeEngine?.stop()
    }

    override fun onDestroy() {
        stopWakeEngine()
        wakeEngine?.destroy()
        wakeEngine = null
        if (activeInstance === this) activeInstance = null
        super.onDestroy()
    }

    private fun updateNotification(statusText: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(statusText))
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.voice_service_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openPending = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPending = PendingIntent.getService(
            this, 1, Intent(this, ForegroundVoiceService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("JARVIS AI Wake Standby")
            .setContentText(statusText)
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "jarvis_voice_service"
        const val NOTIFICATION_ID = 4101
        const val WAKE_PROMPT_NOTIFICATION_ID = 4109
        const val ACTION_STOP = "com.example.action.STOP_VOICE_SERVICE"
        const val ACTION_PAUSE_FOR_COMMAND = "com.example.action.PAUSE_WAKE_FOR_COMMAND"
        const val ACTION_RESUME_STANDBY = "com.example.action.RESUME_WAKE_STANDBY"
        const val EXTRA_WAKE_TRIGGERED = "wake_triggered"

        @Volatile
        private var activeInstance: ForegroundVoiceService? = null

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _isMicActive = MutableStateFlow(false)
        val isMicActive: StateFlow<Boolean> = _isMicActive.asStateFlow()

        private val _lastError = MutableStateFlow<String?>(null)
        val lastError: StateFlow<String?> = _lastError.asStateFlow()

        fun pauseForActiveCommand() {
            activeInstance?.wakeEngine?.pauseForCommand()
        }

        fun resumeStandbyAfterCommand() {
            val svc = activeInstance ?: return
            if (_isRunning.value) {
                svc.wakeEngine?.resumeAfterCommand()
            }
        }
    }
}
