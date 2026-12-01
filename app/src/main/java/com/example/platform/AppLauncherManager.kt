package com.example.platform

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

class AppLauncherManager(private val context: Context) {

    fun listLaunchableApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        return resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            val label = info.loadLabel(pm).toString().ifBlank { pkg }
            InstalledAppInfo(label = label, packageName = pkg)
        }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun launchAppByName(nameQuery: String): String? {
        val q = normalizeAppQuery(nameQuery)
        if (q.isEmpty()) return null

        when {
            q in setOf("settings", "phone settings", "system settings", "সেটিংস", "সেটিং", "सेटिंग्स") -> {
                return if (startIntent(Intent(Settings.ACTION_SETTINGS))) "Settings" else null
            }
            q in setOf("camera", "ক্যামেরা", "कैमरा") -> {
                return if (startIntent(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))) "Camera" else null
            }
            q in setOf("gallery", "photos", "গ্যালারি", "ফটো", "गैलरी") -> {
                val intent = Intent(Intent.ACTION_VIEW).apply { type = "image/*" }
                if (startIntent(intent)) return "Gallery"
            }
            q in setOf("calculator", "ক্যালকুলেটর", "कैलकुलेटर") -> {
                val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_CALCULATOR) }
                if (startIntent(intent)) return "Calculator"
            }
            q in setOf("dialer", "phone", "ফোন", "ডায়ালার", "फोन") -> {
                if (startIntent(Intent(Intent.ACTION_DIAL))) return "Phone"
            }
            q in setOf("clock", "alarm", "ঘড়ি", "অ্যালার্ম", "घड़ी") -> {
                if (startIntent(Intent(AlarmClock.ACTION_SHOW_ALARMS))) return "Clock"
            }
            q in setOf("messages", "sms", "মেসেজ", "ম্যাসেজ", "मैसेज") -> {
                val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_MESSAGING) }
                if (startIntent(intent)) return "Messages"
            }
            q in setOf("contacts", "কন্টাক্টস", "কনট্যাক্টস", "कॉन्टैक्ट्स") -> {
                val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_CONTACTS) }
                if (startIntent(intent)) return "Contacts"
            }
        }

        // Exact & alias dictionary across all major Android / Indian / global apps
        knownAppAliases.entries.firstOrNull { q == it.key || q.contains(it.key) }?.let { entry ->
            for (pkg in entry.value) {
                if (launchPackage(pkg)) {
                    return entry.key.split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
                }
            }
        }

        // Fallback across EVERY launchable app installed on the user's phone
        val apps = listLaunchableApps()
        val matched = findBestAppMatch(q, apps) ?: return null
        return if (launchPackage(matched.packageName)) matched.label else null
    }

    fun searchInsideApp(appQuery: String, searchQuery: String): String? {
        val normApp = normalizeAppQuery(appQuery)
        val cleanSearch = searchQuery.trim()
        if (normApp.isEmpty() || cleanSearch.isEmpty()) return null

        return when {
            normApp.contains("youtube") || normApp.contains("ইউটিউব") || normApp.contains("यूट्यूब") -> {
                val ytIntent = Intent(Intent.ACTION_SEARCH).apply {
                    setPackage("com.google.android.youtube")
                    putExtra("query", cleanSearch)
                }
                if (startIntent(ytIntent)) "YouTube" else {
                    startIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(cleanSearch)}")))
                    "YouTube"
                }
            }
            normApp.contains("play store") || normApp.contains("playstore") || normApp.contains("প্লে স্টোর") -> {
                val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=${Uri.encode(cleanSearch)}"))
                if (startIntent(market)) "Play Store" else {
                    startIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=${Uri.encode(cleanSearch)}")))
                    "Play Store"
                }
            }
            normApp.contains("spotify") || normApp.contains("স্পটিফাই") -> {
                val sp = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                    setPackage("com.spotify.music")
                    putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                    putExtra(SearchManager.QUERY, cleanSearch)
                }
                if (startIntent(sp)) "Spotify" else null
            }
            normApp.contains("map") || normApp.contains("ম্যাপ") -> {
                startIntent(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(cleanSearch)}")))
                "Maps"
            }
            normApp.contains("chrome") || normApp.contains("google") || normApp.contains("ক্রোম") -> {
                startIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(cleanSearch)}")))
                "Chrome"
            }
            normApp.contains("amazon") || normApp.contains("আমাজন") -> {
                startIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.amazon.in/s?k=${Uri.encode(cleanSearch)}")))
                "Amazon"
            }
            normApp.contains("flipkart") || normApp.contains("ফ্লিপকার্ট") -> {
                startIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.flipkart.com/search?q=${Uri.encode(cleanSearch)}")))
                "Flipkart"
            }
            else -> {
                val apps = listLaunchableApps()
                val matched = findBestAppMatch(normApp, apps) ?: return null
                val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
                    setPackage(matched.packageName)
                    putExtra(SearchManager.QUERY, cleanSearch)
                    putExtra("query", cleanSearch)
                }
                if (startIntent(searchIntent)) {
                    matched.label
                } else {
                    // Fallback: launch the target app so Accessibility or user sees it immediately
                    if (launchPackage(matched.packageName)) matched.label else null
                }
            }
        }
    }

    fun launchPackage(packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun startIntent(intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        private val knownAppAliases: Map<String, List<String>> = mapOf(
            "youtube music" to listOf("com.google.android.apps.youtube.music"),
            "youtube" to listOf("com.google.android.youtube"),
            "ইউটিউব" to listOf("com.google.android.youtube"),
            "यूट्यूब" to listOf("com.google.android.youtube"),
            "chrome" to listOf("com.android.chrome"),
            "ক্রোম" to listOf("com.android.chrome"),
            "whatsapp business" to listOf("com.whatsapp.w4b"),
            "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
            "হোয়াটসঅ্যাপ" to listOf("com.whatsapp", "com.whatsapp.w4b"),
            "व्हाट्सएप" to listOf("com.whatsapp", "com.whatsapp.w4b"),
            "play store" to listOf("com.android.vending"),
            "playstore" to listOf("com.android.vending"),
            "প্লে স্টোর" to listOf("com.android.vending"),
            "google maps" to listOf("com.google.android.apps.maps"),
            "maps" to listOf("com.google.android.apps.maps"),
            "ম্যাপস" to listOf("com.google.android.apps.maps"),
            "telegram" to listOf("org.telegram.messenger", "org.thunderdog.challegram"),
            "টেলিগ্রাম" to listOf("org.telegram.messenger"),
            "instagram" to listOf("com.instagram.android"),
            "ইনস্টাগ্রাম" to listOf("com.instagram.android"),
            "facebook" to listOf("com.facebook.katana", "com.facebook.lite"),
            "ফেসবুক" to listOf("com.facebook.katana", "com.facebook.lite"),
            "messenger" to listOf("com.facebook.orca"),
            "spotify" to listOf("com.spotify.music"),
            "স্পটিফাই" to listOf("com.spotify.music"),
            "gmail" to listOf("com.google.android.gm"),
            "জিমেইল" to listOf("com.google.android.gm"),
            "google pay" to listOf("com.google.android.apps.nbu.paisa.user"),
            "gpay" to listOf("com.google.android.apps.nbu.paisa.user"),
            "phonepe" to listOf("com.phonepe.app"),
            "paytm" to listOf("net.one97.paytm"),
            "amazon" to listOf("in.amazon.mShop.android.shopping", "com.amazon.mShop.android.shopping"),
            "flipkart" to listOf("com.flipkart.android"),
            "swiggy" to listOf("in.swiggy.android"),
            "zomato" to listOf("com.application.zomato"),
            "uber" to listOf("com.ubercab"),
            "ola" to listOf("com.olacabs.customer"),
            "netflix" to listOf("com.netflix.mediaclient"),
            "hotstar" to listOf("in.startv.hotstar"),
            "jiocinema" to listOf("com.jio.media.ondemand"),
            "snapchat" to listOf("com.snapchat.android"),
            "truecaller" to listOf("com.truecaller"),
            "chatgpt" to listOf("com.openai.chatgpt"),
            "gemini" to listOf("com.google.android.apps.bard"),
            "files" to listOf("com.google.android.apps.nbu.files", "com.android.documentsui"),
            "drive" to listOf("com.google.android.apps.docs"),
            "calendar" to listOf("com.google.android.calendar"),
            "meet" to listOf("com.google.android.apps.meetings"),
            "zoom" to listOf("us.zoom.videomeetings")
        )

        fun findBestAppMatch(query: String, apps: List<InstalledAppInfo>): InstalledAppInfo? {
            val q = normalizeAppQuery(query)
            if (q.isEmpty() || apps.isEmpty()) return null
            val compactQ = q.replace(" ", "")
            val tokens = q.split(" ").filter { it.length >= 2 }

            return apps.firstOrNull { it.label.lowercase() == q }
                ?: apps.firstOrNull { it.label.lowercase().replace(" ", "") == compactQ }
                ?: apps.firstOrNull { it.label.lowercase().startsWith(q) }
                ?: apps.firstOrNull {
                    it.label.lowercase().contains(q) ||
                        it.label.lowercase().replace(" ", "").contains(compactQ)
                }
                ?: apps.firstOrNull { info ->
                    val lbl = info.label.lowercase()
                    tokens.isNotEmpty() && tokens.all { t -> lbl.contains(t) }
                }
                ?: apps.firstOrNull { it.packageName.lowercase().contains(compactQ) }
        }

        fun normalizeAppQuery(raw: String): String {
            return raw.trim()
                .lowercase()
                .replace(Regex("[.,!?\"']+"), " ")
                .replace(Regex("^(the|my|please|amar|আমার)\\s+"), "")
                .replace(Regex("\\s+(app|application|অ্যাপ|অ্যাপটি|অ্যাপ্লিকেশন|ऐप|एप्लीकेशन|please|দয়া করে)$"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}
