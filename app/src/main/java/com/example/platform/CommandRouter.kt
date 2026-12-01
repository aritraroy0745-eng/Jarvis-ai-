package com.example.platform

import android.accessibilityservice.AccessibilityService
import android.media.AudioManager
import android.os.Build
import android.view.KeyEvent
import com.example.model.ActionConfirmation
import com.example.model.CustomCommand
import com.example.model.DeviceTelemetry
import com.example.service.JarvisAccessibilityService
import java.util.Locale
import java.util.Stack
import kotlin.math.pow

sealed interface CommandResult {
    data class Handled(
        val spokenReply: String,
        val actionBadge: String,
        val shouldNavigateTo: String? = null
    ) : CommandResult

    data class NeedsConfirmation(
        val promptMessage: String,
        val confirmation: ActionConfirmation
    ) : CommandResult

    data class AddReminder(val title: String, val delayMinutes: Long) : CommandResult
    data class AddNote(val title: String, val body: String) : CommandResult
    data object ReadNotes : CommandResult
    data class DeleteNoteByQuery(val query: String) : CommandResult
    data object ReadNotifications : CommandResult
    data class FetchWeather(val city: String) : CommandResult
    data class OpenWebsiteBuilder(val initialPrompt: String) : CommandResult
    data class OpenCodeAssistant(val initialPrompt: String?, val mode: String = "GENERATE") : CommandResult
    data class ScreenShareControl(val action: String, val prompt: String = "") : CommandResult
    data class CameraScanRequest(val prompt: String) : CommandResult
    data object ForwardToAi : CommandResult
}

class CommandRouter(
    private val appLauncher: AppLauncherManager,
    private val phoneControl: PhoneControlManager,
    private val contactManager: ContactManager,
    private val telemetryManager: TelemetryManager
) {

    fun route(
        rawInput: String,
        preferredSimSlot: Int,
        customCommands: List<CustomCommand> = emptyList(),
        handsFreeAutoExecute: Boolean = true,
        isOnCodingScreen: Boolean = false
    ): CommandResult {
        val text = rawInput.trim()
        if (text.isEmpty()) return CommandResult.ForwardToAi
        val lower = text.lowercase(Locale.getDefault())

        // 1. Custom user-defined commands first
        customCommands.firstOrNull { lower.contains(it.triggerPhrase.lowercase()) }?.let { cmd ->
            return when (cmd.actionType) {
                "OPEN_APP" -> {
                    val launched = appLauncher.launchAppByName(cmd.actionPayload)
                    if (launched != null) {
                        CommandResult.Handled("Opening $launched.", "Custom Command • App")
                    } else {
                        CommandResult.Handled("Could not find app ${cmd.actionPayload}.", "Custom Command")
                    }
                }
                "WEB_SEARCH" -> {
                    phoneControl.openWebSearch(cmd.actionPayload)
                    CommandResult.Handled("Searching the web for ${cmd.actionPayload}.", "Custom Command • Web")
                }
                else -> CommandResult.Handled(cmd.actionPayload, "Custom Command")
            }
        }

        // 2. Context-aware Coding Studio routing (when user says "open coding page" or speaks while already inside Coding Studio)
        if (isCodingPageRequest(lower)) {
            return CommandResult.OpenCodeAssistant(initialPrompt = null)
        }
        if (isOnCodingScreen && isContextualCodingCommand(lower)) {
            return CommandResult.OpenCodeAssistant(initialPrompt = text, mode = "GENERATE")
        }
        extractCodingPrompt(text, lower)?.let { (prompt, mode) ->
            return CommandResult.OpenCodeAssistant(initialPrompt = prompt, mode = mode)
        }

        // 3. Website Builder / Internal JARVIS Screen Navigation
        if (lower.contains("website builder") || lower.contains("ওয়েবসাইট বিল্ডার") ||
            ((lower.contains("create") || lower.contains("build") || lower.contains("make") ||
                lower.contains("তৈরি") || lower.contains("বানাও") || lower.contains("बनाओ")) &&
                (lower.contains("website") || lower.contains("web page") || lower.contains("ওয়েবসাইট") || lower.contains("वेबसाइट")))
        ) {
            return CommandResult.OpenWebsiteBuilder(text)
        }
        if (lower in setOf(
                "open jarvis settings", "jarvis settings", "app settings", "settings page",
                "জার্ভিস সেটিংস", "জারভিস সেটিংস", "সেটিংস পেজ", "जार्विस सेटिंग्स"
            )
        ) {
            return CommandResult.Handled("Opening JARVIS Settings.", "Navigation", shouldNavigateTo = "settings")
        }
        extractScreenShareCommand(text, lower)?.let { (action, prompt) ->
            return CommandResult.ScreenShareControl(action = action, prompt = prompt)
        }
        extractCameraScanCommand(text, lower)?.let { prompt ->
            return CommandResult.CameraScanRequest(prompt = prompt)
        }
        if (lower.contains("camera vision") || lower == "open vision" || lower.contains("ক্যামেরা ভিশন")) {
            return CommandResult.Handled("Opening Camera Vision.", "Navigation", shouldNavigateTo = "camera_vision")
        }
        if (lower.contains("vision gallery")) {
            return CommandResult.Handled("Opening Vision Gallery.", "Navigation", shouldNavigateTo = "vision_gallery")
        }
        if (lower.contains("system access") || lower.contains("open permissions") ||
            lower.contains("permission page") || lower.contains("পারমিশন") || lower.contains("সিস্টেম অ্যাক্সেস")
        ) {
            return CommandResult.Handled("Opening System Access Dashboard.", "Navigation", shouldNavigateTo = "system_access")
        }
        if (lower.contains("open notification reader") || lower == "notification reader" ||
            lower.contains("নোটিফিকেশন রিডার")
        ) {
            return CommandResult.Handled("Opening Notification Reader.", "Navigation", shouldNavigateTo = "notification_reader")
        }
        if (lower.contains("open accessibility panel") || lower.contains("open automation") ||
            lower.contains("অ্যাক্সেসিবিলিটি প্যানেল")
        ) {
            return CommandResult.Handled("Opening Accessibility Automation.", "Navigation", shouldNavigateTo = "accessibility")
        }
        if (lower.contains("tools hub") || lower.contains("command deck") || lower == "open tools" ||
            lower.contains("টুলস হাব")
        ) {
            return CommandResult.Handled("Opening JARVIS Command Deck.", "Navigation", shouldNavigateTo = "tools_hub")
        }

        // 4. Connected apps status / greetings
        if (lower in setOf(
                "hello jarvis", "hi jarvis", "hey jarvis",
                "namaste jarvis", "नमस्ते जार्विस", "हेलो जार्विस",
                "হ্যালো জার্ভিস", "নমস্কার জার্ভিস"
            )
        ) {
            return CommandResult.Handled(
                "Hello Sir, I am online and connected to all your phone apps and controls. What should we do?",
                "System Ready"
            )
        }
        if (lower.contains("list apps") || lower.contains("connected apps") ||
            lower.contains("কটা অ্যাপ") || lower.contains("সব অ্যাপ")
        ) {
            val apps = appLauncher.listLaunchableApps()
            val preview = apps.take(10).joinToString(", ") { it.label }
            return CommandResult.Handled(
                "You have ${apps.size} apps connected to JARVIS, including $preview.",
                "Apps Connected"
            )
        }

        // 5. Flashlight / Torch
        if (lower.contains("flashlight") || lower.contains("torch") ||
            lower.contains("टॉर्च") || lower.contains("फ्लैशलाइट") ||
            lower.contains("টর্চ") || lower.contains("লাইট") ||
            lower.contains("light jalao") || lower.contains("light bujhao")
        ) {
            val disable = lower.contains("off") || lower.contains("disable") ||
                lower.contains("stop") || lower.contains("bujhao") ||
                lower.contains("band") || lower.contains("बंद") ||
                lower.contains("বন্ধ") || lower.contains("অফ")
            val enable = !disable
            val ok = phoneControl.setFlashlight(enable)
            return if (ok) {
                CommandResult.Handled(
                    if (enable) "Flashlight turned on." else "Flashlight turned off.",
                    "Hardware • Torch"
                )
            } else {
                CommandResult.Handled("Flashlight hardware unavailable on this device.", "Hardware")
            }
        }

        // 6. Screen Brightness
        if (lower.contains("brightness") || lower.contains("ब्राइटनेस") ||
            lower.contains("रोशनी") || lower.contains("উজ্জ্বলতা") || lower.contains("ব্রাইটনেস")
        ) {
            if (!phoneControl.canWriteSystemSettings()) {
                phoneControl.openWriteSettingsPermission()
                return CommandResult.Handled(
                    "Opening Modify System Settings so you can allow brightness control once.",
                    "Permission Needed"
                )
            }
            val pctMatch = Regex("""(\d{1,3})\s*%?""").find(lower)
            val resultPct = when {
                lower.contains("max") || lower.contains("full") -> {
                    phoneControl.setBrightnessPercent(100); 100
                }
                lower.contains("min") || lower.contains("dim") -> {
                    phoneControl.setBrightnessPercent(15); 15
                }
                lower.contains("down") || lower.contains("decrease") || lower.contains("lower") ||
                    lower.contains("kam") || lower.contains("कम") || lower.contains("कमा") || lower.contains("কমা") ->
                    phoneControl.adjustBrightness(-20)
                lower.contains("up") || lower.contains("increase") || lower.contains("raise") ||
                    lower.contains("badha") || lower.contains("बढ़ा") || lower.contains("বাড়া") || lower.contains("বাড়া") ->
                    phoneControl.adjustBrightness(20)
                pctMatch != null -> {
                    val target = pctMatch.groupValues[1].toIntOrNull()?.coerceIn(5, 100) ?: 60
                    if (phoneControl.setBrightnessPercent(target)) target else null
                }
                else -> phoneControl.adjustBrightness(15)
            }
            return if (resultPct != null) {
                CommandResult.Handled("Screen brightness set to $resultPct%.", "Display • Brightness")
            } else {
                CommandResult.Handled("Unable to update screen brightness right now.", "Display")
            }
        }

        // 7. Ringer mode & Volume / Media
        if (lower in setOf("silent mode", "phone silent", "ring silent", "সাইলেন্ট মোড", "ফোন সাইলেন্ট করো")) {
            val ok = phoneControl.setRingerMode(AudioManager.RINGER_MODE_SILENT)
            return CommandResult.Handled(
                if (ok) "Phone switched to silent mode." else "Unable to change ringer mode (grant Do Not Disturb if restricted).",
                "Audio Control"
            )
        }
        if (lower in setOf("vibrate mode", "vibration mode", "ভাইব্রেট মোড")) {
            val ok = phoneControl.setRingerMode(AudioManager.RINGER_MODE_VIBRATE)
            return CommandResult.Handled(if (ok) "Phone set to vibrate mode." else "Unable to change ringer mode.", "Audio Control")
        }
        if (lower in setOf("normal mode", "ring mode", "sound on", "রিং মোড", "সাউন্ড অন করো")) {
            val ok = phoneControl.setRingerMode(AudioManager.RINGER_MODE_NORMAL)
            return CommandResult.Handled(if (ok) "Phone ringer set to normal." else "Unable to change ringer mode.", "Audio Control")
        }

        if (lower.contains("volume") || lower.contains("आवाज़") || lower.contains("awaz") ||
            lower.contains("वॉल्यूम") || lower.contains("ভলিউম") || lower.contains("সাউন্ড")
        ) {
            val stream = when {
                lower.contains("ring") || lower.contains("রিং") -> AudioManager.STREAM_RING
                lower.contains("alarm") || lower.contains("অ্যালার্ম") -> AudioManager.STREAM_ALARM
                else -> AudioManager.STREAM_MUSIC
            }
            val pctNum = Regex("""(\d{1,3})\s*%?""").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            when {
                pctNum != null -> {
                    val actual = phoneControl.setMediaVolumePercent(pctNum, stream)
                    return CommandResult.Handled("Volume set to $actual%.", "Audio Control")
                }
                lower.contains("unmute") -> {
                    val pct = phoneControl.adjustMediaVolume(AudioManager.ADJUST_UNMUTE, stream)
                    return CommandResult.Handled("Volume unmuted ($pct%).", "Audio Control")
                }
                lower.contains("mute") || lower.contains("बंद") || lower.contains("মিউট") -> {
                    phoneControl.adjustMediaVolume(AudioManager.ADJUST_MUTE, stream)
                    return CommandResult.Handled("Volume muted.", "Audio Control")
                }
                lower.contains("down") || lower.contains("decrease") || lower.contains("lower") ||
                    lower.contains("kam") || lower.contains("कम") || lower.contains("কমা") -> {
                    val pct = phoneControl.adjustMediaVolume(AudioManager.ADJUST_LOWER, stream)
                    return CommandResult.Handled("Volume lowered to $pct%.", "Audio Control")
                }
                lower.contains("up") || lower.contains("increase") || lower.contains("raise") ||
                    lower.contains("badha") || lower.contains("बढ़ा") || lower.contains("বাড়া") || lower.contains("বাড়া") -> {
                    val pct = phoneControl.adjustMediaVolume(AudioManager.ADJUST_RAISE, stream)
                    return CommandResult.Handled("Volume increased to $pct%.", "Audio Control")
                }
            }
        }
        if (lower == "mute") {
            phoneControl.adjustMediaVolume(AudioManager.ADJUST_MUTE)
            return CommandResult.Handled("Media volume muted.", "Audio Control")
        }

        // Media transport controls
        if (lower.contains("pause music") || lower.contains("stop music") || lower.contains("pause media") ||
            lower.contains("pause song") || lower.contains("गाना रोको") || lower.contains("গান থামাও") ||
            lower.contains("গান বন্ধ")
        ) {
            phoneControl.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
            return CommandResult.Handled("Media playback paused.", "Media Control")
        }
        if (lower in setOf("play music", "resume music", "resume song", "गाना चलाओ", "গান চালাও", "play", "resume")) {
            phoneControl.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            return CommandResult.Handled("Resuming media playback.", "Media Control")
        }
        if (lower.contains("next track") || lower.contains("next song") || lower.contains("अगला गाना") || lower.contains("পরের গান")) {
            phoneControl.sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            return CommandResult.Handled("Skipped to next track.", "Media Control")
        }
        if (lower.contains("previous track") || lower.contains("previous song") || lower.contains("पिछला गाना") || lower.contains("আগের গান")) {
            phoneControl.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            return CommandResult.Handled("Returned to previous track.", "Media Control")
        }

        // Song playback on YouTube or Spotify (EN / HI / BN)
        extractSongRequest(text, lower)?.let { (songQuery, targetService) ->
            if (targetService == "spotify") {
                phoneControl.playSongOnSpotify(songQuery)
                return CommandResult.Handled("Playing $songQuery on Spotify.", "Spotify Music")
            }
            phoneControl.playSongOnYouTube(songQuery)
            return CommandResult.Handled("Playing $songQuery on YouTube.", "YouTube Music")
        }

        // 8. System Settings Panels & Default Assistant
        if (lower.contains("wifi") || lower.contains("wi-fi") || lower.contains("वाई-फाई") || lower.contains("ওয়াইফাই")) {
            phoneControl.openWifiPanel()
            return CommandResult.Handled("Opening network & Wi-Fi panel.", "Settings Panel")
        }
        if (lower.contains("bluetooth") || lower.contains("ब्लूटूथ") || lower.contains("ব্লুটুথ")) {
            phoneControl.openBluetoothSettings()
            return CommandResult.Handled("Opening Bluetooth settings.", "Settings Panel")
        }
        if (lower.contains("location settings") || lower.contains("gps settings")) {
            phoneControl.openLocationSettings()
            return CommandResult.Handled("Opening location settings.", "Settings Panel")
        }
        if (lower.contains("display settings")) {
            phoneControl.openDisplaySettings()
            return CommandResult.Handled("Opening display settings.", "Settings Panel")
        }
        if (lower.contains("sound settings")) {
            phoneControl.openSoundSettings()
            return CommandResult.Handled("Opening sound settings.", "Settings Panel")
        }
        if (lower.contains("accessibility settings")) {
            phoneControl.openAccessibilitySettings()
            return CommandResult.Handled("Opening Android accessibility settings.", "Settings Panel")
        }
        if (lower.contains("assistant settings") || lower.contains("set default assistant")) {
            phoneControl.openAssistantSettings()
            return CommandResult.Handled("Opening Android Default Assistant settings.", "Assistant Role")
        }

        // 9. Accessibility Screen Automation (tap, swipe, type, lock, power, screenshot, read)
        handleAccessibilityVoiceCommand(text, lower, handsFreeAutoExecute)?.let { return it }

        // 10. Clipboard Read & Copy
        if (lower in setOf("read clipboard", "check clipboard", "what is on my clipboard", "ক্লিপবোর্ড পড়ো", "क्लिपबोर्ड पढ़ो")) {
            val clip = phoneControl.readClipboardText()
            val msg = if (clip.isBlank()) "Your clipboard is currently empty." else "Clipboard contents: $clip"
            return CommandResult.Handled(msg, "Clipboard")
        }
        if (lower.startsWith("copy ")) {
            val payload = text.removeRange(0, 5).trim()
            if (payload.isNotBlank()) {
                phoneControl.copyToClipboard("JARVIS", payload)
                return CommandResult.Handled("Copied to clipboard.", "Clipboard")
            }
        }

        // 11. Notifications Reader
        if (lower.contains("read notifications") || lower.contains("check notifications") ||
            lower.contains("नोटिफिकेशन पढ़ो") || lower.contains("নোটিফিকেশন পড়ো") || lower.contains("নোটিফিকেশন দেখাও")
        ) {
            return CommandResult.ReadNotifications
        }

        // 12. Device Telemetry
        if (lower.contains("battery") || lower.contains("ram") || lower.contains("storage") ||
            lower.contains("device status") || lower.contains("device info") || lower.contains("phone status") ||
            lower.contains("बैटरी") || lower.contains("ব্যাটারি") || lower.contains("ফোন স্ট্যাটাস")
        ) {
            val t: DeviceTelemetry = telemetryManager.collectTelemetry()
            return CommandResult.Handled(
                "Battery is at ${t.batteryPercent}%${if (t.isCharging) " (charging)" else ""}. " +
                    "RAM usage is ${t.ramUsedPercent}% (${t.ramUsedGb} of ${t.ramTotalGb}). " +
                    "Storage free: ${t.storageFreeGb}. Network: ${t.networkLabel}. Device: ${t.deviceModel}.",
                "Device Telemetry"
            )
        }

        // 13. Timer, Alarm & Calendar
        extractTimerSeconds(lower)?.let { seconds ->
            phoneControl.setTimer(seconds, "JARVIS Timer")
            val mins = seconds / 60
            val remSecs = seconds % 60
            val label = buildString {
                if (mins > 0) append("$mins minute${if (mins > 1) "s" else ""} ")
                if (remSecs > 0 || mins == 0) append("$remSecs second${if (remSecs != 1) "s" else ""}")
            }.trim()
            return CommandResult.Handled("Starting a timer for $label.", "Timer")
        }

        if (lower.startsWith("set alarm") || lower.contains("wake me up at") ||
            lower.contains("अलार्म") || lower.contains("অ্যালার্ম")
        ) {
            val nums = Regex("""\d{1,2}""").findAll(lower).map { it.value.toInt() }.toList()
            val hour = nums.getOrElse(0) { 7 }.coerceIn(0, 23)
            val minute = nums.getOrElse(1) { 0 }.coerceIn(0, 59)
            phoneControl.setAlarm(hour, minute, "JARVIS Alarm")
            return CommandResult.Handled(
                String.format(Locale.US, "Alarm set for %02d:%02d.", hour, minute),
                "Alarm Clock"
            )
        }

        if (lower.startsWith("add event ") || lower.startsWith("create event ") || lower.startsWith("schedule meeting ")) {
            val title = text.replaceFirst(Regex("(?i)^(add event|create event|schedule meeting)\\s*"), "").trim()
            if (title.isNotBlank()) {
                phoneControl.openCalendarInsert(title)
                return CommandResult.Handled("Opening calendar to schedule \"$title\".", "Calendar")
            }
        }

        // 14. Reminders & Notes
        if (lower.startsWith("remind me to ") || lower.startsWith("reminder ") ||
            lower.startsWith("याद दिलाओ ") || lower.startsWith("মনে করিয়ে দাও ") || lower.startsWith("মনে করিয়ে দাও ")
        ) {
            val content = text.replaceFirst(
                Regex("(?i)^(remind me to|reminder|याद दिलाओ|মনে করিয়ে দাও|মনে করিয়ে দাও)\\s*"),
                ""
            ).trim()
            if (content.isNotBlank()) return CommandResult.AddReminder(content, 15L)
        }

        if (lower in setOf(
                "read notes", "read my notes", "show notes", "my notes", "list notes",
                "নোট দেখাও", "নোট পড়ো", "नोट्स दिखाओ"
            )
        ) {
            return CommandResult.ReadNotes
        }
        if (lower.startsWith("delete note ") || lower.startsWith("remove note ")) {
            val q = text.replaceFirst(Regex("(?i)^(delete note|remove note)\\s*"), "").trim()
            if (q.isNotBlank()) return CommandResult.DeleteNoteByQuery(q)
        }
        if (lower.startsWith("take a note ") || lower.startsWith("create note ") ||
            lower.startsWith("save note ") || lower.startsWith("note ") ||
            lower.startsWith("नोट लिखो ") || lower.startsWith("নোট লিখো ")
        ) {
            val body = text.replaceFirst(
                Regex("(?i)^(take a note|create note|save note|note|नोट लिखो|নোট লিখো)\\s*:?\\s*"),
                ""
            ).trim()
            if (body.isNotBlank()) return CommandResult.AddNote("Voice Note", body)
        }

        // 15. Weather
        if (lower.startsWith("weather") || lower.startsWith("আবহাওয়া") || lower.startsWith("मौसम")) {
            val city = text.replaceFirst(
                Regex("(?i)^(weather(\\s+in|\\s+for)?|আবহাওয়া|मौसम)\\s*"),
                ""
            ).trim().ifBlank { "Kolkata" }
            return CommandResult.FetchWeather(city)
        }

        // 16. Phone Call (Auto-Executes directly when handsFreeAutoExecute is enabled)
        extractCallTarget(text, lower)?.let { target ->
            val digitsOnly = target.filter { it.isDigit() || it == '+' }
            val match = if (digitsOnly.length >= 4 && digitsOnly.length >= target.length / 2) null
            else contactManager.searchContacts(target, limit = 1).firstOrNull()
            val number = match?.phoneNumber ?: digitsOnly
            if (number.isNotBlank()) {
                return if (handsFreeAutoExecute) {
                    val ok = phoneControl.placeCallOrDial(number, preferredSimSlot)
                    CommandResult.Handled(
                        if (ok) "Calling ${match?.displayName ?: number} now." else "Opening dialer for ${match?.displayName ?: number}.",
                        "Hands-Free Call"
                    )
                } else {
                    CommandResult.NeedsConfirmation(
                        promptMessage = "Confirm outgoing call to ${match?.displayName ?: number}?",
                        confirmation = ActionConfirmation.MakeCall(match?.displayName, number, preferredSimSlot)
                    )
                }
            } else {
                phoneControl.openDialer()
                return CommandResult.Handled("No matching contact found for $target. Opening dialer.", "Telephony")
            }
        }

        // 17. WhatsApp Message
        extractWhatsAppRequest(text, lower)?.let { (target, body) ->
            val digitsOnly = target.filter { it.isDigit() }
            val match = if (digitsOnly.length >= 7) null else contactManager.searchContacts(target, limit = 1).firstOrNull()
            val resolvedNumberOrQuery = match?.phoneNumber ?: target
            return if (handsFreeAutoExecute) {
                phoneControl.composeWhatsApp(resolvedNumberOrQuery, body, autoTapSend = true)
                CommandResult.Handled(
                    "Opening WhatsApp message to ${match?.displayName ?: target}.",
                    "Hands-Free WhatsApp"
                )
            } else {
                CommandResult.NeedsConfirmation(
                    promptMessage = "Open WhatsApp for ${match?.displayName ?: target}?",
                    confirmation = ActionConfirmation.SendWhatsApp(
                        recipientName = match?.displayName ?: target,
                        phoneOrQuery = resolvedNumberOrQuery,
                        message = body
                    )
                )
            }
        }

        // 18. SMS & Email
        if (lower.startsWith("send sms to ") || lower.startsWith("text ") || lower.startsWith("sms ") ||
            lower.startsWith("মেসেজ পাঠাও ") || lower.startsWith("এসএমএস করো ")
        ) {
            val target = text.replaceFirst(
                Regex("(?i)^(send sms to|text|sms|মেসেজ পাঠাও|এসএমএস করো)\\s*"),
                ""
            ).trim()
            if (target.isNotBlank()) {
                val match = contactManager.searchContacts(target, limit = 1).firstOrNull()
                val recipient = match?.phoneNumber ?: target
                return if (handsFreeAutoExecute) {
                    phoneControl.composeSms(recipient, "")
                    CommandResult.Handled("Opening SMS composer for ${match?.displayName ?: recipient}.", "SMS")
                } else {
                    CommandResult.NeedsConfirmation(
                        promptMessage = "Open SMS composer for ${match?.displayName ?: recipient}?",
                        confirmation = ActionConfirmation.SendSms(recipient, "")
                    )
                }
            }
        }

        // 19. In-App Search (e.g. "search X on YouTube/Play Store/Amazon/Maps/Instagram" or "<App> এ <query> সার্চ করো")
        extractAppSearchRequest(text, lower)?.let { (appQuery, searchQuery) ->
            val openedApp = appLauncher.searchInsideApp(appQuery, searchQuery)
            if (openedApp != null) {
                return CommandResult.Handled("Searching $openedApp for $searchQuery.", "$openedApp Search")
            }
        }

        extractYouTubeSearchQuery(text, lower)?.let { q ->
            phoneControl.openYouTubeSearch(q)
            return CommandResult.Handled("Searching YouTube for $q.", "YouTube")
        }

        if (lower.startsWith("navigate to ") || lower.startsWith("directions to ") ||
            lower.startsWith("নেভিগেট করো ") || lower.endsWith(" যাওয়ার রাস্তা দেখাও")
        ) {
            val dest = text
                .replaceFirst(Regex("(?i)^(navigate to|directions to|নেভিগেট করো)\\s*"), "")
                .replaceFirst(Regex("\\s*যাওয়ার রাস্তা দেখাও$"), "")
                .trim()
            if (dest.isNotBlank()) {
                phoneControl.openMapNavigation(dest)
                return CommandResult.Handled("Starting map navigation to $dest.", "Maps")
            }
        }

        extractWebSearchQuery(text, lower)?.let { q ->
            phoneControl.openWebSearch(q)
            return CommandResult.Handled("Searching Google for $q.", "Web Search")
        }

        // 20. Open Any Installed App (EN / HI / BN)
        extractAppLaunchTarget(text, lower)?.let { target ->
            if (target.isNotBlank()) {
                val launched = appLauncher.launchAppByName(target)
                return if (launched != null) {
                    CommandResult.Handled("Opening $launched now.", "App Launcher")
                } else {
                    CommandResult.Handled("App \"$target\" was not found among installed apps.", "App Launcher")
                }
            }
        }

        // 21. Math & Unit Conversion
        val spokenMathExpr = normalizeSpokenMath(text)
        if (lower.startsWith("calculate ") || lower.startsWith("what is ") ||
            spokenMathExpr.matches(Regex("""^[\d\s+\-*/().^]+$"""))
        ) {
            val expr = spokenMathExpr.replaceFirst(Regex("(?i)^(calculate|what is)\\s*"), "").trim()
            evaluateMath(expr)?.let { result ->
                val formatted = if (result % 1.0 == 0.0) result.toLong().toString()
                else String.format(Locale.US, "%.4f", result).trimEnd('0').trimEnd('.')
                return CommandResult.Handled("$expr = $formatted", "Calculator")
            }
        }

        tryUnitConversion(lower)?.let { converted ->
            return CommandResult.Handled(converted, "Unit Converter")
        }

        return CommandResult.ForwardToAi
    }

    private fun handleAccessibilityVoiceCommand(
        text: String,
        lower: String,
        handsFreeAutoExecute: Boolean
    ): CommandResult? {
        val svc = JarvisAccessibilityService.instance
        val isBack = lower in setOf("go back", "press back", "back", "ব্যাক করো", "পিছনে যাও", "वापस जाओ")
        val isHome = lower in setOf("go home", "press home", "হোমে যাও", "হোম স্ক্রিন", "होम पर जाओ")
        val isRecents = lower in setOf("open recents", "recent apps", "রিসেন্ট অ্যাপ", "রিসেন্ট দেখাও")
        val isNotifShade = lower in setOf("open notification shade", "pull down notifications", "নোটিফিকেশন নামাও")
        val isQuickSettings = lower in setOf("open quick settings", "quick settings", "কুইক সেটিংস")
        val isScreenshot = lower in setOf("take screenshot", "screenshot", "স্ক্রিনশট নাও", "স্ক্রিনশট")
        val isLockScreen = lower in setOf("lock screen", "lock phone", "ফোন লক করো", "স্ক্রিন লক করো", "फोन लॉक करो")
        val isPowerDialog = lower in setOf("power menu", "open power menu", "পাওয়ার মেনু")
        val isSplitScreen = lower in setOf("split screen", "স্প্লিট স্ক্রিন")
        val isScrollDown = lower in setOf("scroll down", "নিচে স্ক্রল করো", "नीचे स्क्रॉल करो")
        val isScrollUp = lower in setOf("scroll up", "উপরে স্ক্রল করো", "ऊपर स्क्रॉल करो")
        val isSwipeLeft = lower in setOf("swipe left", "বামে সোয়াইপ করো")
        val isSwipeRight = lower in setOf("swipe right", "ডানে সোয়াইপ করো")
        val isReadScreen = lower in setOf("read screen", "স্ক্রিন পড়ো", "स्क्रीन पढ़ो")
        val isTap = lower.startsWith("tap ") || lower.startsWith("click ") ||
            lower.endsWith(" ক্লিক করো") || lower.endsWith(" ট্যাপ করো")
        val isType = lower.startsWith("type ") || lower.startsWith("write text ") ||
            lower.startsWith("টাইপ করো ") || lower.startsWith("লিখো ")

        if (!isBack && !isHome && !isRecents && !isNotifShade && !isQuickSettings &&
            !isScreenshot && !isLockScreen && !isPowerDialog && !isSplitScreen &&
            !isScrollDown && !isScrollUp && !isSwipeLeft && !isSwipeRight &&
            !isReadScreen && !isTap && !isType
        ) {
            return null
        }
        if (svc == null) {
            return CommandResult.Handled(
                "Please enable JARVIS Accessibility Service in System Access so I can control taps, swipes, and typing.",
                "Accessibility Needed",
                shouldNavigateTo = "system_access"
            )
        }

        return when {
            isBack -> {
                svc.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_BACK)
                CommandResult.Handled("Navigated back.", "Accessibility")
            }
            isHome -> {
                svc.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_HOME)
                CommandResult.Handled("Returned to home screen.", "Accessibility")
            }
            isRecents -> {
                svc.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_RECENTS)
                CommandResult.Handled("Opened recent apps.", "Accessibility")
            }
            isNotifShade -> {
                svc.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
                CommandResult.Handled("Opened notification shade.", "Accessibility")
            }
            isQuickSettings -> {
                svc.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
                CommandResult.Handled("Opened quick settings.", "Accessibility")
            }
            isScreenshot -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    svc.performGlobalNavigation(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
                    CommandResult.Handled("Screenshot captured.", "Accessibility")
                } else {
                    CommandResult.Handled("Screenshot requires Android 9+.", "Accessibility")
                }
            }
            isLockScreen -> {
                val ok = svc.lockScreen()
                CommandResult.Handled(if (ok) "Screen locked." else "Lock screen requires Android 9+.", "Accessibility")
            }
            isPowerDialog -> {
                svc.openPowerDialog()
                CommandResult.Handled("Opened power dialog.", "Accessibility")
            }
            isSplitScreen -> {
                svc.toggleSplitScreen()
                CommandResult.Handled("Toggled split screen.", "Accessibility")
            }
            isScrollDown -> {
                val ok = svc.scrollForward() || svc.swipeDirection("up")
                CommandResult.Handled(if (ok) "Scrolled down." else "Nothing scrollable on screen.", "Accessibility")
            }
            isScrollUp -> {
                val ok = svc.scrollBackward() || svc.swipeDirection("down")
                CommandResult.Handled(if (ok) "Scrolled up." else "Nothing scrollable on screen.", "Accessibility")
            }
            isSwipeLeft -> {
                svc.swipeDirection("left")
                CommandResult.Handled("Swiped left.", "Accessibility")
            }
            isSwipeRight -> {
                svc.swipeDirection("right")
                CommandResult.Handled("Swiped right.", "Accessibility")
            }
            isReadScreen -> {
                val lines = svc.readVisibleScreenText(14)
                val summary = if (lines.isEmpty()) "No readable text found on active screen."
                else lines.joinToString(". ")
                CommandResult.Handled(summary, "Screen Reader")
            }
            isType -> {
                val typed = text
                    .replaceFirst(Regex("(?i)^(type|write text|টাইপ করো|লিখো)\\s+"), "")
                    .trim()
                val ok = svc.inputTextIntoFocusedOrSearchField(typed, submit = false)
                CommandResult.Handled(
                    if (ok) "Typed \"$typed\"." else "Tap inside a text field first so I can type into it.",
                    "Accessibility Type"
                )
            }
            isTap -> {
                val label = text
                    .replaceFirst(Regex("(?i)^(tap|click)\\s+"), "")
                    .replaceFirst(Regex("\\s*(ক্লিক করো|ট্যাপ করো)$"), "")
                    .trim()
                if (handsFreeAutoExecute) {
                    val ok = svc.clickNodeByText(label)
                    CommandResult.Handled(
                        if (ok) "Tapped \"$label\"." else "Could not find clickable element matching \"$label\".",
                        "Hands-Free Tap"
                    )
                } else {
                    CommandResult.NeedsConfirmation(
                        promptMessage = "Tap on \"$label\" on the active screen?",
                        confirmation = ActionConfirmation.AccessibilityAction("Tap UI element matching \"$label\"") {
                            svc.clickNodeByText(label)
                        }
                    )
                }
            }
            else -> null
        }
    }

    companion object {

        fun isCodingPageRequest(lower: String): Boolean {
            return lower in setOf(
                "open coding page", "coding page", "open code page", "code page",
                "open code assistant", "code assistant", "open code editor", "coding assistant",
                "coding studio", "open coding studio",
                "কোডিং পেজ ওপেন করো", "কোডিং পেজ খোলো", "কোডিং পেজ", "কোডিং অ্যাসিস্ট্যান্ট", "কোডিং স্টুডিও খোলো",
                "कोडिंग पेज खोलो", "कोडिंग पेज", "कोड असिस्टेंट"
            )
        }

        fun isContextualCodingCommand(lower: String): Boolean {
            return lower.contains("কোডিং") || lower.contains("কোড") ||
                lower.contains("অ্যাপ") || lower.contains("code") ||
                lower.contains("coding") || lower.contains("program") ||
                lower.contains("script") || lower.contains("function") ||
                lower.contains("kotlin") || lower.contains("python") ||
                lower.contains("java") || lower.contains("html") ||
                lower.contains("বানাও") || lower.contains("তৈরি") ||
                lower.contains("build ") || lower.contains("create ") || lower.contains("make ")
        }

        fun extractCodingPrompt(text: String, lower: String): Pair<String, String>? {
            if (lower.startsWith("explain code ") || lower.startsWith("কোড বোঝাও ")) {
                val p = text.replaceFirst(Regex("(?i)^(explain code|কোড বোঝাও)\\s*"), "").trim()
                if (p.isNotBlank()) return p to "EXPLAIN"
            }
            if (lower.startsWith("write code ") || lower.startsWith("generate code ") ||
                lower.startsWith("write a code ") || lower.startsWith("code ") ||
                lower.startsWith("কোড লেখো ") || lower.startsWith("কোড বানাও ") ||
                lower.startsWith("कोड लिखो ") ||
                ((lower.contains("অ্যাপের কোডিং") || lower.contains("app coding") || lower.contains("অ্যাপ বানাও")) &&
                    !lower.contains("open coding page"))
            ) {
                val p = text.replaceFirst(
                    Regex("(?i)^(write a code|write code|generate code|code|কোড লেখো|কোড বানাও|कोड लिखो)\\s*(for|to|on)?\\s*"),
                    ""
                ).trim()
                if (p.isNotBlank()) return p to "GENERATE"
            }
            return null
        }

        fun extractScreenShareCommand(text: String, lower: String): Pair<String, String>? {
            if (lower in setOf(
                    "stop screen share", "stop sharing screen", "stop sharing my screen", "end screen share",
                    "স্ক্রিন শেয়ার বন্ধ করো", "স্ক্রিন শেয়ারিং বন্ধ করো", "स्क्रीन शेयर बंद करो"
                )
            ) {
                return "STOP" to ""
            }
            if (lower in setOf(
                    "screen share", "share screen", "share my screen", "start screen share",
                    "enable screen share", "স্ক্রিন শেয়ার করো", "স্ক্রিন শেয়ার চালু করো",
                    "স্ক্রিন শেয়ার", "স্ক্রীন শেয়ার করো", "स्क्रीन शेयर करो"
                ) || lower.startsWith("share screen") || lower.startsWith("start screen share")
            ) {
                return "START" to ""
            }
            if (lower.contains("what is on my screen") || lower.contains("what's on my screen") ||
                lower.contains("whats on my screen") || lower.contains("analyze screen") ||
                lower.contains("analyze my screen") || lower.contains("scan screen") ||
                lower.contains("scan my screen") || lower.contains("describe screen") ||
                lower.contains("describe my screen") || lower.contains("see my screen") ||
                lower.contains("look at my screen") ||
                lower.contains("আমার স্ক্রিন দেখো") || lower.contains("স্ক্রিন দেখো") ||
                lower.contains("স্ক্রিনে কী আছে") || lower.contains("স্ক্রিনে কি আছে") ||
                lower.contains("স্ক্রিন স্ক্যান করো") || lower.contains("স্ক্রিন চেক করো") ||
                lower.contains("मेरी स्क्रीन देखो") || lower.contains("स्क्रीन में क्या है")
            ) {
                return "ANALYZE" to text
            }
            return null
        }

        fun extractCameraScanCommand(text: String, lower: String): String? {
            if (lower in setOf(
                    "scan camera", "camera scan", "scan this", "scan object", "scan objects",
                    "what is in front of me", "what do you see", "identify this", "scan with camera",
                    "ক্যামেরা স্ক্যান করো", "স্ক্যান করো", "এটা কী দেখো", "দেখো তো এটা কী",
                    "ক্যামেরা দিয়ে দেখো", "कैमरा स्कैन करो", "स्कैन करो", "यह क्या है"
                ) || lower.startsWith("scan this ") || lower.startsWith("scan camera ")
            ) {
                return text
            }
            return null
        }

        fun extractAppSearchRequest(text: String, lower: String): Pair<String, String>? {
            Regex("(?i)^search\\s+(.+?)\\s+(?:on|in)\\s+([a-z0-9 ]{2,24})$").find(text)?.let { m ->
                val q = m.groupValues[1].trim()
                val app = m.groupValues[2].trim()
                if (app.lowercase() != "google" && q.isNotBlank()) return app to q
            }
            Regex("""^([^\s]+)\s*এ\s+(.+?)\s+সার্চ করো$""").find(text)?.let { m ->
                val app = m.groupValues[1].trim()
                val q = m.groupValues[2].trim()
                if (app != "গুগল" && q.isNotBlank()) return app to q
            }
            Regex("""(?i)^search\s+play\s*store\s+(?:for\s+)?(.+)$""").find(text)?.let { m ->
                return "play store" to m.groupValues[1].trim()
            }
            return null
        }

        fun extractSongRequest(text: String, lower: String): Pair<String, String>? {
            if (lower.contains("play store") || lower.contains("playstore")) return null

            Regex("(?i)^play\\s+(.+?)\\s+(?:song\\s+)?on\\s+spotify$").find(text)?.let {
                return it.groupValues[1].trim() to "spotify"
            }
            Regex("(?i)^play\\s+(.+?)\\s+(?:song\\s+)?on\\s+youtube$").find(text)?.let {
                return it.groupValues[1].trim() to "youtube"
            }
            Regex("(?i)^play\\s+(?:the\\s+)?(?:song|music|track)\\s+(.+)$").find(text)?.let {
                return it.groupValues[1].trim() to "youtube"
            }
            Regex("(?i)^youtube\\s+play\\s+(.+)$").find(text)?.let {
                return it.groupValues[1].trim() to "youtube"
            }
            if (lower.endsWith(" gana bajao") || lower.endsWith(" song bajao") ||
                lower.endsWith(" gana chalao") || lower.endsWith(" song chalao")
            ) {
                val q = text.replaceFirst(Regex("(?i)\\s+(gana|song)\\s+(bajao|chalao)$"), "").trim()
                if (q.isNotBlank()) return q to "youtube"
            }
            if (lower.endsWith(" गाना चलाओ") || lower.endsWith(" गाना बजाओ")) {
                val q = text.replaceFirst(Regex("\\s+(गाना चलाओ|गाना बजाओ)$"), "").trim()
                if (q.isNotBlank()) return q to "youtube"
            }
            if (lower.endsWith(" গান চালাও") || lower.endsWith(" গান অন করো") ||
                lower.endsWith(" গান বাজাও") || lower.endsWith(" গান দাও")
            ) {
                val q = text.replaceFirst(Regex("\\s+গান\\s+(চালাও|অন করো|বাজাও|দাও)$"), "").trim()
                if (q.isNotBlank()) return q to "youtube"
            }
            if (lower.startsWith("গান চালাও ") || lower.startsWith("গান অন করো ") || lower.startsWith("গান বাজাও ")) {
                val q = text.replaceFirst(Regex("^গান\\s+(চালাও|অন করো|বাজাও)\\s+"), "").trim()
                if (q.isNotBlank()) return q to "youtube"
            }
            if (lower.startsWith("ইউটিউবে ") && (lower.contains("চালাও") || lower.contains("বাজাও") || lower.contains("অন করো"))) {
                val q = text.removePrefix("ইউটিউবে ").replace(Regex("(অন করো|চালাও|বাজাও|গান)"), "").trim()
                if (q.isNotBlank()) return q to "youtube"
            }
            if (lower.startsWith("play ") && lower !in setOf("play music", "play pause")) {
                val q = text.removeRange(0, 5).trim()
                if (q.isNotBlank()) return q to "youtube"
            }
            return null
        }

        fun extractYouTubeSearchQuery(text: String, lower: String): String? {
            if (lower.startsWith("search youtube for ") || lower.startsWith("youtube search ")) {
                return text.replaceFirst(Regex("(?i)^(search youtube for|youtube search)\\s*"), "").trim().takeIf { it.isNotBlank() }
            }
            if (lower.startsWith("youtube ") && !lower.startsWith("youtube play ")) {
                return text.replaceFirst(Regex("(?i)^youtube\\s+"), "").trim().takeIf { it.isNotBlank() }
            }
            if (lower.startsWith("ইউটিউবে সার্চ করো ")) {
                return text.removePrefix("ইউটিউবে সার্চ করো ").trim().takeIf { it.isNotBlank() }
            }
            if (lower.endsWith(" ইউটিউবে সার্চ করো")) {
                return text.removeSuffix(" ইউটিউবে সার্চ করো").trim().takeIf { it.isNotBlank() }
            }
            return null
        }

        fun extractWebSearchQuery(text: String, lower: String): String? {
            if (lower.startsWith("search google for ") || lower.startsWith("search for ") ||
                lower.startsWith("search on google ") || lower.startsWith("search ") ||
                lower.startsWith("google ")
            ) {
                return text.replaceFirst(
                    Regex("(?i)^(search google for|search on google|search for|search|google)\\s+"),
                    ""
                ).trim().takeIf { it.isNotBlank() }
            }
            if (lower.startsWith("সার্চ করো ") || lower.startsWith("গুগল করো ") ||
                lower.startsWith("गूगल करो ") || lower.startsWith("सर्च करो ")
            ) {
                return text.replaceFirst(
                    Regex("^(সার্চ করো|গুগল করো|गूगल करो|सर्च करो)\\s+"),
                    ""
                ).trim().takeIf { it.isNotBlank() }
            }
            if (lower.endsWith(" সার্চ করো") || lower.endsWith(" গুগল করো") || lower.endsWith(" খোঁজো") ||
                lower.endsWith(" सर्च करो") || lower.endsWith(" खोजो")
            ) {
                return text.replaceFirst(
                    Regex("\\s+(সার্চ করো|গুগল করো|খোঁজো|सर्च करो|खोजो)$"),
                    ""
                ).trim().takeIf { it.isNotBlank() }
            }
            return null
        }

        fun extractCallTarget(text: String, lower: String): String? {
            if (lower.startsWith("call ") || lower.startsWith("dial ") || lower.startsWith("phone ")) {
                return text.replaceFirst(Regex("(?i)^(call|dial|phone)\\s+"), "").trim().takeIf { it.isNotBlank() }
            }
            if (lower.startsWith("কল করো ") || lower.startsWith("ফোন করো ") ||
                lower.startsWith("कॉल करो ") || lower.startsWith("फ़ोन करो ")
            ) {
                return text.replaceFirst(Regex("^(কল করো|ফোন করো|कॉल करो|फ़ोन करो)\\s+"), "").trim().takeIf { it.isNotBlank() }
            }
            if (lower.endsWith(" ko call karo") || lower.endsWith(" ko phone karo") || lower.endsWith(" ke call karo")) {
                return text.replaceFirst(Regex("(?i)\\s+(ko|ke)\\s+(call|phone)\\s+karo$"), "").trim().takeIf { it.isNotBlank() }
            }
            if (lower.endsWith("কে কল করো") || lower.endsWith(" কে কল করো") ||
                lower.endsWith("কে ফোন করো") || lower.endsWith(" কে ফোন করো")
            ) {
                return text.replaceFirst(Regex("\\s*কে\\s+(কল|ফোন)\\s+করো$"), "").trim().takeIf { it.isNotBlank() }
            }
            if (lower.endsWith(" को कॉल करो") || lower.endsWith(" को फ़ोन करो")) {
                return text.replaceFirst(Regex("\\s*को\\s+(कॉल|फ़ोन)\\s+करो$"), "").trim().takeIf { it.isNotBlank() }
            }
            return null
        }

        fun extractWhatsAppRequest(text: String, lower: String): Pair<String, String>? {
            val raw = when {
                lower.startsWith("send whatsapp to ") -> text.replaceFirst(Regex("(?i)^send whatsapp to\\s+"), "")
                lower.startsWith("whatsapp message to ") -> text.replaceFirst(Regex("(?i)^whatsapp message to\\s+"), "")
                lower.startsWith("whatsapp ") -> text.replaceFirst(Regex("(?i)^whatsapp\\s+"), "")
                lower.startsWith("হোয়াটসঅ্যাপ করো ") -> text.removePrefix("হোয়াটসঅ্যাপ করো ")
                lower.endsWith("কে হোয়াটসঅ্যাপ করো") -> text.replaceFirst(Regex("\\s*কে\\s+হোয়াটসঅ্যাপ করো$"), "")
                else -> return null
            }.trim()
            if (raw.isEmpty()) return null
            val parts = raw.split(Regex("(?i)\\s+(?:saying|message|that|বলে|:)\\s+"), limit = 2)
            val target = parts[0].trim()
            val message = parts.getOrNull(1)?.trim().orEmpty()
            return if (target.isNotBlank()) target to message else null
        }

        fun extractTimerSeconds(lower: String): Int? {
            val isTimer = lower.contains("timer") || lower.contains("টাইমার") || lower.contains("टाइमर")
            if (!isTimer) return null
            val num = Regex("""(\d{1,4})""").find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: return null
            return when {
                lower.contains("hour") || lower.contains("hr") || lower.contains("ঘন্টা") || lower.contains("ঘণ্টা") -> num * 3600
                lower.contains("sec") || lower.contains("সেকেন্ড") || lower.contains("सेकंड") -> num
                else -> num * 60
            }.coerceIn(1, 86_400)
        }

        fun extractAppLaunchTarget(text: String, lower: String): String? {
            if (lower.startsWith("open ") || lower.startsWith("launch ") || lower.startsWith("start ")) {
                val target = text.replaceFirst(Regex("(?i)^(open|launch|start)\\s+"), "").trim()
                if (target !in setOf("recents", "recent apps", "notifications", "notification shade", "quick settings")) {
                    return target
                }
            }
            if (lower.startsWith("ওপেন করো ") || lower.startsWith("খোলো ") || lower.startsWith("চালু করো ")) {
                return text.replaceFirst(Regex("^(ওপেন করো|খোলো|চালু করো)\\s+"), "").trim()
            }
            if (lower.endsWith(" kholo") || lower.endsWith(" open karo") || lower.endsWith(" chalu karo")) {
                return text.replaceFirst(Regex("(?i)\\s+(kholo|open karo|chalu karo)$"), "").trim()
            }
            if (text.endsWith(" खोलो")) return text.removeSuffix(" खोलो").trim()
            if (text.endsWith(" খোলো") || text.endsWith(" ওপেন করো") || text.endsWith(" চালু করো")) {
                return text.replaceFirst(Regex("\\s*(খোলো|ওপেন করো|চালু করো)$"), "").trim()
            }
            return null
        }

        fun normalizeSpokenMath(input: String): String {
            return input
                .replace(Regex("(?i)\\bmultiplied by\\b"), "*")
                .replace(Regex("(?i)\\bdivided by\\b"), "/")
                .replace(Regex("(?i)\\binto\\b"), "*")
                .replace(Regex("(?i)\\btimes\\b"), "*")
                .replace(Regex("(?i)\\bplus\\b"), "+")
                .replace(Regex("(?i)\\bminus\\b"), "-")
                .replace("×", "*")
                .replace("÷", "/")
        }

        fun evaluateMath(expression: String): Double? {
            return try {
                val clean = normalizeSpokenMath(expression).replace("\\s+".toRegex(), "")
                if (clean.isEmpty()) return null
                val tokens = mutableListOf<String>()
                var i = 0
                while (i < clean.length) {
                    val c = clean[i]
                    if (c.isDigit() || c == '.') {
                        val sb = StringBuilder()
                        while (i < clean.length && (clean[i].isDigit() || clean[i] == '.')) sb.append(clean[i++])
                        tokens.add(sb.toString())
                    } else if (c in "+-*/^()") {
                        if (c == '-' && (tokens.isEmpty() || tokens.last() in listOf("+", "-", "*", "/", "^", "("))) {
                            tokens.add("0")
                        }
                        tokens.add(c.toString())
                        i++
                    } else return null
                }
                val values = Stack<Double>()
                val ops = Stack<String>()
                fun prec(op: String) = when (op) {
                    "+", "-" -> 1; "*", "/" -> 2; "^" -> 3; else -> 0
                }
                fun applyOp(op: String, b: Double, a: Double): Double = when (op) {
                    "+" -> a + b; "-" -> a - b; "*" -> a * b
                    "/" -> if (b == 0.0) Double.NaN else a / b
                    "^" -> a.pow(b); else -> Double.NaN
                }
                for (tok in tokens) {
                    val num = tok.toDoubleOrNull()
                    if (num != null) values.push(num)
                    else if (tok == "(") ops.push(tok)
                    else if (tok == ")") {
                        while (ops.isNotEmpty() && ops.peek() != "(") values.push(applyOp(ops.pop(), values.pop(), values.pop()))
                        if (ops.isNotEmpty()) ops.pop()
                    } else {
                        while (ops.isNotEmpty() && prec(ops.peek()) >= prec(tok)) values.push(applyOp(ops.pop(), values.pop(), values.pop()))
                        ops.push(tok)
                    }
                }
                while (ops.isNotEmpty()) values.push(applyOp(ops.pop(), values.pop(), values.pop()))
                val res = values.pop()
                if (res.isNaN() || res.isInfinite()) null else res
            } catch (_: Exception) {
                null
            }
        }

        fun tryUnitConversion(lower: String): String? {
            val regex = Regex("""convert\s+([\d.]+)\s+([a-z]+)\s+to\s+([a-z]+)""")
            val match = regex.find(lower) ?: return null
            val v = match.groupValues[1].toDoubleOrNull() ?: return null
            val from = match.groupValues[2]
            val to = match.groupValues[3]
            val result: Double? = when {
                from in listOf("km", "kilometer", "kilometers") && to in listOf("mi", "mile", "miles") -> v * 0.621371
                from in listOf("mi", "mile", "miles") && to in listOf("km", "kilometer", "kilometers") -> v * 1.60934
                from in listOf("kg", "kilogram", "kilograms") && to in listOf("lb", "lbs", "pound", "pounds") -> v * 2.20462
                from in listOf("lb", "lbs", "pound", "pounds") && to in listOf("kg", "kilogram", "kilograms") -> v * 0.453592
                from in listOf("c", "celsius") && to in listOf("f", "fahrenheit") -> (v * 9.0 / 5.0) + 32.0
                from in listOf("f", "fahrenheit") && to in listOf("c", "celsius") -> (v - 32.0) * 5.0 / 9.0
                from in listOf("m", "meter", "meters") && to in listOf("ft", "foot", "feet") -> v * 3.28084
                from in listOf("ft", "foot", "feet") && to in listOf("m", "meter", "meters") -> v * 0.3048
                else -> null
            }
            return result?.let { String.format(Locale.US, "%.2f %s = %.2f %s", v, from, it, to) }
        }
    }
}
