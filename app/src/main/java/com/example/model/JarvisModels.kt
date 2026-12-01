package com.example.model

enum class OrbState(val label: String) {
    IDLE("STANDBY"),
    LISTENING("LISTENING"),
    THINKING("ANALYZING"),
    SPEAKING("SPEAKING"),
    VISION("VISION SCAN"),
    PROCESSING("PROCESSING"),
    ERROR("SYSTEM ALERT"),
    WAKE_WORD("WAKE STANDBY")
}

enum class AiProvider(
    val displayName: String,
    val badge: String,
    val keyHint: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val defaultEndpoint: String
) {
    GEMINI(
        displayName = "Google Gemini",
        badge = "✦",
        keyHint = "AIza...",
        defaultModel = "gemini-2.5-flash",
        suggestedModels = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.5-pro",
            "gemini-2.0-flash"
        ),
        defaultEndpoint = "https://generativelanguage.googleapis.com/v1beta"
    ),
    GROQ(
        displayName = "Groq Cloud",
        badge = "⚡",
        keyHint = "gsk_...",
        defaultModel = "llama-3.3-70b-versatile",
        suggestedModels = listOf(
            "llama-3.3-70b-versatile",
            "llama-3.1-8b-instant",
            "meta-llama/llama-4-scout-17b-16e-instruct",
            "mixtral-8x7b-32768"
        ),
        defaultEndpoint = "https://api.groq.com/openai/v1/chat/completions"
    ),
    CLAUDE(
        displayName = "Anthropic Claude",
        badge = "◈",
        keyHint = "sk-ant-...",
        defaultModel = "claude-sonnet-4-20250514",
        suggestedModels = listOf(
            "claude-sonnet-4-20250514",
            "claude-3-7-sonnet-20250219",
            "claude-3-5-haiku-20241022"
        ),
        defaultEndpoint = "https://api.anthropic.com/v1/messages"
    ),
    OPENAI(
        displayName = "OpenAI",
        badge = "◎",
        keyHint = "sk-...",
        defaultModel = "gpt-4o-mini",
        suggestedModels = listOf(
            "gpt-4o-mini",
            "gpt-4o",
            "o4-mini"
        ),
        defaultEndpoint = "https://api.openai.com/v1/chat/completions"
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        badge = "⟡",
        keyHint = "sk-or-...",
        defaultModel = "openai/gpt-4o-mini",
        suggestedModels = listOf(
            "openai/gpt-4o-mini",
            "anthropic/claude-3.7-sonnet",
            "google/gemini-2.5-flash",
            "deepseek/deepseek-chat-v3-0324"
        ),
        defaultEndpoint = "https://openrouter.ai/api/v1/chat/completions"
    ),
    CUSTOM(
        displayName = "Antigravity / Custom",
        badge = "⌘",
        keyHint = "Custom Bearer / Key",
        defaultModel = "gpt-4o-mini",
        suggestedModels = listOf(
            "gpt-4o-mini",
            "claude-sonnet-4",
            "gemini-2.5-flash"
        ),
        defaultEndpoint = "https://api.openai.com/v1/chat/completions"
    )
}

enum class JarvisThemeStyle(val displayName: String, val badge: String) {
    ARC_BLUE("Arc Blue", "⚡"),
    AMBER_GOLD("Amber Gold", "👑"),
    CYBER_PURPLE("Cyber Purple", "◈"),
    EMERALD_GREEN("Emerald Green", "✦"),
    ICE_WHITE("Ice White", "❄"),
    NEON_RED("Neon Red", "◆")
}

enum class HomeScreenStyle(val displayName: String, val badge: String, val description: String) {
    ARC_3D("Arc 3D", "⚡", "Full 3D holographic core with orbital telemetry"),
    CYBER_HUD("Cyber HUD", "🌐", "Tactical multi-panel digital command dashboard")
}

enum class PersonalityMode(
    val displayName: String,
    val badge: String,
    val summary: String,
    val systemInstruction: String
) {
    JARVIS(
        displayName = "JARVIS",
        badge = "⚡",
        summary = "Warm, intelligent, articulate robotic companion",
        systemInstruction = "You are JARVIS, an intelligent, crisp, loyal personal robotic AI companion."
    ),
    GF(
        displayName = "GF",
        badge = "💖",
        summary = "Friendly, caring, affectionate companion",
        systemInstruction = "You are a friendly, warm, caring, and supportive conversational companion with respectful boundaries."
    ),
    PRO(
        displayName = "Pro",
        badge = "💼",
        summary = "Executive business & productivity strategist",
        systemInstruction = "You are a crisp, executive-grade business and productivity strategist."
    ),
    ASSIST(
        displayName = "Assist",
        badge = "🤖",
        summary = "Ultra-concise, task-focused execution mode",
        systemInstruction = "You are a concise, deterministic task-execution assistant. Keep replies brief and actionable."
    )
}

enum class AppLanguage(val displayName: String, val nativeName: String, val bcp47: String) {
    AUTO("Auto Detect", "Auto", "en-US"),
    ENGLISH("English", "English", "en-US"),
    HINDI("Hindi", "हिन्दी", "hi-IN"),
    BENGALI("Bengali", "বাংলা", "bn-IN")
}

enum class VoiceProfile(
    val voiceName: String,
    val tone: String,
    val defaultPitch: Float,
    val isMale: Boolean
) {
    CHARON("Charon (Male)", "Deep Robotic & Resonant", 0.84f, true),
    FENRIR("Fenrir (Male)", "Crisp & Authoritative", 0.90f, true),
    PUCK("Puck (Male)", "Upbeat & Agile", 0.98f, true),
    KORE("Kore (Female)", "Warm & Balanced", 1.04f, false),
    AOEDE("Aoede (Female)", "Calm & Melodic", 1.08f, false),
    ZEPHYR("Zephyr (Female)", "Bright & Conversational", 1.12f, false)
}

enum class PermissionCategory(
    val id: String,
    val title: String,
    val rationale: String,
    val isSpecialSetting: Boolean
) {
    MICROPHONE(
        id = "mic",
        title = "Microphone Access",
        rationale = "Required for continuous Hello JARVIS wake-word and voice commands.",
        isSpecialSetting = false
    ),
    CAMERA(
        id = "camera",
        title = "Camera Vision",
        rationale = "Required for real-time CameraX visual intelligence, OCR, and flashlight control.",
        isSpecialSetting = false
    ),
    CONTACTS(
        id = "contacts",
        title = "Contacts Access",
        rationale = "Required to resolve contact names for instant voice calling and messaging.",
        isSpecialSetting = false
    ),
    PHONE_SIM(
        id = "phone",
        title = "Phone Calls & SIM",
        rationale = "Required to inspect active SIM slots and place direct hands-free voice calls.",
        isSpecialSetting = false
    ),
    NOTIFICATIONS(
        id = "notifications",
        title = "Notifications & Reader",
        rationale = "Required to post alerts and read incoming messages aloud on your command.",
        isSpecialSetting = true
    ),
    ACCESSIBILITY(
        id = "accessibility",
        title = "Accessibility Automation",
        rationale = "Allows full hands-free tap, scroll, swipe, type, WhatsApp send, and screen control across any app.",
        isSpecialSetting = true
    ),
    BATTERY(
        id = "battery",
        title = "Battery – Unrestricted Background",
        rationale = "Prevents Android from pausing JARVIS wake-word listening outside the app.",
        isSpecialSetting = true
    ),
    OVERLAY(
        id = "overlay",
        title = "Display Over Other Apps",
        rationale = "Required for the Live Voice HUD Overlay & Floating Orb over any screen.",
        isSpecialSetting = true
    ),
    WRITE_SETTINGS(
        id = "write_settings",
        title = "Modify System Settings (Brightness)",
        rationale = "Allows JARVIS to adjust screen brightness directly on voice command.",
        isSpecialSetting = true
    ),
    DEFAULT_ASSISTANT(
        id = "default_assistant",
        title = "Default Digital Assistant",
        rationale = "Set JARVIS as your phone's default digital assistant for power/gesture wake.",
        isSpecialSetting = true
    )
}

data class PermissionStatusItem(
    val category: PermissionCategory,
    val isGranted: Boolean,
    val detailText: String
)

data class SimOption(
    val slotIndex: Int, // -1 = Ask, 0 = SIM 1, 1 = SIM 2
    val label: String,
    val carrierName: String
)

data class ChatMessage(
    val id: Long = 0L,
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isPreviewAi: Boolean = false,
    val actionNote: String? = null
)

data class AiMemoryItem(
    val id: Long = 0L,
    val title: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class ReminderItem(
    val id: Long = 0L,
    val title: String,
    val triggerAtMillis: Long,
    val isCompleted: Boolean = false
)

data class NoteItem(
    val id: Long = 0L,
    val title: String,
    val body: String,
    val updatedAt: Long = System.currentTimeMillis()
)

data class WebsiteProject(
    val id: Long = 0L,
    val name: String,
    val siteType: String,
    val prompt: String,
    val htmlCode: String,
    val cssCode: String,
    val jsCode: String,
    val updatedAt: Long = System.currentTimeMillis()
)

data class CustomCommand(
    val id: Long = 0L,
    val triggerPhrase: String,
    val actionType: String, // "OPEN_APP", "SPEAK_RESPONSE", "WEB_SEARCH"
    val actionPayload: String
)

data class NotificationLogItem(
    val id: Long = 0L,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val receivedAt: Long = System.currentTimeMillis()
)

data class DeviceTelemetry(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val ramUsedPercent: Int = 42,
    val ramUsedGb: String = "3.4 GB",
    val ramTotalGb: String = "8.0 GB",
    val storageUsedPercent: Int = 35,
    val storageFreeGb: String = "64.0 GB",
    val networkLabel: String = "Wi-Fi",
    val isNetworkConnected: Boolean = true,
    val currentTime: String = "--:--",
    val currentDate: String = "---",
    val deviceModel: String = "",
    val androidVersion: String = ""
)

data class WeatherInfo(
    val city: String,
    val temperatureC: Double,
    val feelsLikeC: Double,
    val windKmh: Double,
    val humidityPercent: Int,
    val condition: String
)

sealed interface ActionConfirmation {
    data class MakeCall(val contactName: String?, val phoneNumber: String, val simSlot: Int) : ActionConfirmation
    data class SendSms(val recipient: String, val message: String) : ActionConfirmation
    data class SendWhatsApp(val recipientName: String?, val phoneOrQuery: String, val message: String) : ActionConfirmation
    data class AccessibilityAction(val summary: String, val onConfirm: () -> Unit) : ActionConfirmation
}

data class JarvisSettings(
    val userName: String = "Sir",
    val aiProvider: AiProvider = AiProvider.GEMINI,
    val selectedModelId: String = "gemini-2.5-flash",
    val selectedLiveModelId: String = "gemini-2.5-flash",
    val customAiEndpoint: String = "https://api.openai.com/v1/chat/completions",
    val customAiModel: String = "gpt-4o-mini",
    val voiceProfile: VoiceProfile = VoiceProfile.CHARON,
    val speechSpeed: Float = 1.0f,
    val voicePitch: Float = 1.0f,
    val speakingVolume: Float = 0.95f,
    val language: AppLanguage = AppLanguage.AUTO,
    val preferredSimSlot: Int = -1,
    val personality: PersonalityMode = PersonalityMode.JARVIS,
    val homeStyle: HomeScreenStyle = HomeScreenStyle.ARC_3D,
    val themeStyle: JarvisThemeStyle = JarvisThemeStyle.ARC_BLUE,
    val wakeWordEnabled: Boolean = false,
    val handsFreeAutoExecute: Boolean = true,
    val continuousVoiceMode: Boolean = true,
    val privacyMode: Boolean = true,
    val aiMemoryEnabled: Boolean = true,
    val accessibilityMasterEnabled: Boolean = false,
    val notificationReaderEnabled: Boolean = false,
    val allowedNotificationPackages: Set<String> = setOf(
        "com.whatsapp",
        "com.google.android.apps.messaging",
        "org.telegram.messenger"
    ),
    val emergencyContactName: String = "",
    val emergencyContactNumber: String = "",
    val lowPowerOrbMode: Boolean = false,
    val openRouterEndpoint: String = "https://openrouter.ai/api/v1/chat/completions",
    val openRouterModel: String = "openai/gpt-4o-mini"
)
