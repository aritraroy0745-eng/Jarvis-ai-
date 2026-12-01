package com.example.platform

import android.Manifest
import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.service.JarvisAccessibilityService
import kotlin.math.roundToInt

class PhoneControlManager(private val context: Context) {

    var isTorchOn: Boolean = false
        private set

    private val mainHandler = Handler(Looper.getMainLooper())

    fun setFlashlight(enable: Boolean): Boolean {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false
            cm.setTorchMode(cameraId, enable)
            isTorchOn = enable
            true
        } catch (_: Exception) {
            false
        }
    }

    fun placeCallOrDial(number: String, simSlot: Int = -1): Boolean {
        val clean = number.trim()
        if (clean.isEmpty()) return false
        val hasCallPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:${Uri.encode(clean)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (simSlot >= 0) {
                putExtra("com.android.phone.extra.slot", simSlot)
                putExtra("simSlot", simSlot)
                tryAssignPhoneAccountHandle(this, simSlot)
            }
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun tryAssignPhoneAccountHandle(intent: Intent, simSlot: Int) {
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_PHONE_STATE
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        try {
            val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return
            val accounts = telecom.callCapablePhoneAccounts
            if (simSlot in accounts.indices) {
                intent.putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, accounts[simSlot])
            }
        } catch (_: SecurityException) {
            // Safe ignore
        }
    }

    fun openDialer(number: String = ""): Boolean {
        val uri = if (number.isNotBlank()) Uri.parse("tel:${Uri.encode(number)}") else Uri.parse("tel:")
        return startSafeActivity(Intent(Intent.ACTION_DIAL, uri))
    }

    fun composeSms(recipient: String, body: String): Boolean {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(recipient)}")).apply {
            putExtra("sms_body", body)
        }
        return startSafeActivity(intent)
    }

    fun composeEmail(recipient: String = "", subject: String = "", body: String = ""): Boolean {
        val uri = if (recipient.isNotBlank()) Uri.parse("mailto:${Uri.encode(recipient)}") else Uri.parse("mailto:")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
        }
        return startSafeActivity(intent)
    }

    fun composeWhatsApp(phoneOrQuery: String, message: String, autoTapSend: Boolean = false): Boolean {
        val digits = phoneOrQuery.filter { it.isDigit() }
        val url = if (digits.length >= 7) {
            "https://wa.me/$digits?text=${Uri.encode(message)}"
        } else {
            "https://api.whatsapp.com/send?text=${Uri.encode(message)}"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        val launched = startSafeActivity(intent)
        if (launched && autoTapSend && message.isNotBlank()) {
            // If Accessibility Service is active, attempt to tap WhatsApp's Send button after window opens
            mainHandler.postDelayed({
                val acc = JarvisAccessibilityService.instance ?: return@postDelayed
                acc.clickNodeByText("Send")
            }, 1450L)
        }
        return launched
    }

    fun adjustMediaVolume(direction: Int, stream: Int = AudioManager.STREAM_MUSIC): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0
        am.adjustStreamVolume(stream, direction, AudioManager.FLAG_SHOW_UI)
        val current = am.getStreamVolume(stream)
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        return ((current * 100f) / max).toInt()
    }

    fun setMediaVolumePercent(percent: Int, stream: Int = AudioManager.STREAM_MUSIC): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        val target = ((percent.coerceIn(0, 100) / 100f) * max).roundToInt().coerceIn(0, max)
        am.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
        return ((target * 100f) / max).toInt()
    }

    fun setRingerMode(mode: Int): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return runCatching {
            am.ringerMode = mode
            true
        }.getOrDefault(false)
    }

    fun getMediaVolumePercent(): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return ((current * 100f) / max).toInt()
    }

    fun sendMediaKey(keyCode: Int): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        val now = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        return true
    }

    fun canWriteSystemSettings(): Boolean = Settings.System.canWrite(context)

    fun getBrightnessPercent(): Int {
        val raw = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(128)
        return ((raw / 255f) * 100f).roundToInt().coerceIn(0, 100)
    }

    fun setBrightnessPercent(percent: Int): Boolean {
        if (!canWriteSystemSettings()) return false
        return runCatching {
            val clamped = percent.coerceIn(4, 100)
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val value = ((clamped / 100f) * 255f).roundToInt().coerceIn(10, 255)
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                value
            )
            true
        }.getOrDefault(false)
    }

    fun adjustBrightness(deltaPercent: Int): Int? {
        if (!canWriteSystemSettings()) return null
        val target = (getBrightnessPercent() + deltaPercent).coerceIn(5, 100)
        return if (setBrightnessPercent(target)) target else null
    }

    fun openWriteSettingsPermission(): Boolean =
        startSafeActivity(
            Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
        )

    fun setAlarm(hour: Int, minute: Int, label: String = "JARVIS Alarm"): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        return startSafeActivity(intent)
    }

    fun setTimer(seconds: Int, label: String = "JARVIS Timer"): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceIn(1, 86_400))
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        return startSafeActivity(intent)
    }

    fun openClockAlarms(): Boolean = startSafeActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS))

    fun openCamera(): Boolean = startSafeActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))

    fun openGallery(): Boolean = startSafeActivity(Intent(Intent.ACTION_VIEW).apply { type = "image/*" })

    fun openCalculator(): Boolean = startSafeActivity(
        Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_CALCULATOR) }
    )

    fun openCalendarInsert(title: String, beginMillis: Long = System.currentTimeMillis() + 3_600_000L): Boolean {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, beginMillis + 3_600_000L)
        }
        return startSafeActivity(intent)
    }

    fun openWebSearch(query: String): Boolean {
        val uri = Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
        return startSafeActivity(Intent(Intent.ACTION_VIEW, uri))
    }

    fun openUrl(url: String): Boolean {
        val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        return startSafeActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized)))
    }

    fun openPlayStoreSearch(query: String): Boolean {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=${Uri.encode(query)}"))
        return if (startSafeActivity(market)) true else {
            startSafeActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=${Uri.encode(query)}")))
        }
    }

    fun openYouTubeSearch(query: String): Boolean = playSongOnYouTube(query)

    fun playSongOnSpotify(query: String): Boolean {
        val clean = query.trim()
        if (clean.isEmpty()) return false
        val spotifyIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            setPackage("com.spotify.music")
            putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            putExtra(SearchManager.QUERY, clean)
        }
        if (startSafeActivity(spotifyIntent)) return true
        return playSongOnYouTube(clean)
    }

    fun playSongOnYouTube(query: String): Boolean {
        val clean = query.trim()
        if (clean.isEmpty()) return false
        val playIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            putExtra(SearchManager.QUERY, clean)
        }
        if (startSafeActivity(playIntent)) return true

        val ytSearchIntent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra("query", clean)
        }
        if (startSafeActivity(ytSearchIntent)) return true

        val webUri = Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(clean)}")
        return startSafeActivity(Intent(Intent.ACTION_VIEW, webUri))
    }

    fun openMapNavigation(destination: String): Boolean {
        val uri = Uri.parse("geo:0,0?q=${Uri.encode(destination)}")
        return startSafeActivity(Intent(Intent.ACTION_VIEW, uri))
    }

    fun openWifiPanel(): Boolean {
        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Settings.Panel.ACTION_INTERNET_CONNECTIVITY
        } else {
            Settings.ACTION_WIFI_SETTINGS
        }
        return startSafeActivity(Intent(action))
    }

    fun openBluetoothSettings(): Boolean = startSafeActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    fun openLocationSettings(): Boolean = startSafeActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    fun openDisplaySettings(): Boolean = startSafeActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
    fun openSoundSettings(): Boolean = startSafeActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
    fun openAccessibilitySettings(): Boolean = startSafeActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    fun openSystemSettings(): Boolean = startSafeActivity(Intent(Settings.ACTION_SETTINGS))

    fun openAssistantSettings(): Boolean {
        return startSafeActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) ||
            startSafeActivity(Intent(Settings.ACTION_SETTINGS))
    }

    fun readClipboardText(): String {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
        val clip = cm.primaryClip ?: return ""
        if (clip.itemCount == 0) return ""
        return clip.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun startSafeActivity(intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
