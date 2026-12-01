package com.example.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.platform.PermissionManager

class WakeWordManager(
    private val context: Context,
    private val permissionManager: PermissionManager
) {
    fun setWakeWordActive(enabled: Boolean): Boolean {
        return if (enabled) {
            if (!permissionManager.hasMicPermission()) return false
            val intent = Intent(context, ForegroundVoiceService::class.java)
            ContextCompat.startForegroundService(context, intent)
            true
        } else {
            val stopIntent = Intent(context, ForegroundVoiceService::class.java).apply {
                action = ForegroundVoiceService.ACTION_STOP
            }
            context.startService(stopIntent)
            true
        }
    }
}
