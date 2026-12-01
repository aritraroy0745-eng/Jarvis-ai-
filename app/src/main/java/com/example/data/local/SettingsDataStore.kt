package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AiProvider
import com.example.model.AppLanguage
import com.example.model.HomeScreenStyle
import com.example.model.JarvisSettings
import com.example.model.JarvisThemeStyle
import com.example.model.PersonalityMode
import com.example.model.VoiceProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_preferences")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val MODEL_ID = stringPreferencesKey("selected_model_id")
        val LIVE_MODEL_ID = stringPreferencesKey("selected_live_model_id")
        val CUSTOM_ENDPOINT = stringPreferencesKey("custom_ai_endpoint")
        val CUSTOM_MODEL = stringPreferencesKey("custom_ai_model")
        val VOICE_PROFILE = stringPreferencesKey("voice_profile")
        val SPEECH_SPEED = floatPreferencesKey("speech_speed")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val SPEAKING_VOLUME = floatPreferencesKey("speaking_volume")
        val LANGUAGE = stringPreferencesKey("language")
        val PREFERRED_SIM = intPreferencesKey("preferred_sim")
        val PERSONALITY = stringPreferencesKey("personality")
        val HOME_STYLE = stringPreferencesKey("home_style")
        val THEME_STYLE = stringPreferencesKey("theme_style")
        val WAKE_WORD = booleanPreferencesKey("wake_word_enabled")
        val HANDS_FREE_AUTO = booleanPreferencesKey("hands_free_auto_execute")
        val CONTINUOUS_VOICE = booleanPreferencesKey("continuous_voice_mode")
        val PRIVACY_MODE = booleanPreferencesKey("privacy_mode")
        val AI_MEMORY = booleanPreferencesKey("ai_memory_enabled")
        val ACCESSIBILITY_MASTER = booleanPreferencesKey("accessibility_master_enabled")
        val NOTIF_READER = booleanPreferencesKey("notification_reader_enabled")
        val ALLOWED_NOTIF_PACKAGES = stringSetPreferencesKey("allowed_notif_packages")
        val EMERGENCY_NAME = stringPreferencesKey("emergency_contact_name")
        val EMERGENCY_NUMBER = stringPreferencesKey("emergency_contact_number")
        val LOW_POWER_ORB = booleanPreferencesKey("low_power_orb_mode")
        val OPENROUTER_ENDPOINT = stringPreferencesKey("openrouter_endpoint")
        val OPENROUTER_MODEL = stringPreferencesKey("openrouter_model")
    }

    val settingsFlow: Flow<JarvisSettings> = context.jarvisDataStore.data.map { prefs ->
        fromPrefs(prefs)
    }

    suspend fun update(transform: (JarvisSettings) -> JarvisSettings) {
        context.jarvisDataStore.edit { prefs ->
            val current = fromPrefs(prefs)
            val next = transform(current)
            prefs[Keys.USER_NAME] = next.userName
            prefs[Keys.AI_PROVIDER] = next.aiProvider.name
            prefs[Keys.MODEL_ID] = next.selectedModelId
            prefs[Keys.LIVE_MODEL_ID] = next.selectedLiveModelId
            prefs[Keys.CUSTOM_ENDPOINT] = next.customAiEndpoint
            prefs[Keys.CUSTOM_MODEL] = next.customAiModel
            prefs[Keys.VOICE_PROFILE] = next.voiceProfile.name
            prefs[Keys.SPEECH_SPEED] = next.speechSpeed
            prefs[Keys.VOICE_PITCH] = next.voicePitch
            prefs[Keys.SPEAKING_VOLUME] = next.speakingVolume
            prefs[Keys.LANGUAGE] = next.language.name
            prefs[Keys.PREFERRED_SIM] = next.preferredSimSlot
            prefs[Keys.PERSONALITY] = next.personality.name
            prefs[Keys.HOME_STYLE] = next.homeStyle.name
            prefs[Keys.THEME_STYLE] = next.themeStyle.name
            prefs[Keys.WAKE_WORD] = next.wakeWordEnabled
            prefs[Keys.HANDS_FREE_AUTO] = next.handsFreeAutoExecute
            prefs[Keys.CONTINUOUS_VOICE] = next.continuousVoiceMode
            prefs[Keys.PRIVACY_MODE] = next.privacyMode
            prefs[Keys.AI_MEMORY] = next.aiMemoryEnabled
            prefs[Keys.ACCESSIBILITY_MASTER] = next.accessibilityMasterEnabled
            prefs[Keys.NOTIF_READER] = next.notificationReaderEnabled
            prefs[Keys.ALLOWED_NOTIF_PACKAGES] = next.allowedNotificationPackages
            prefs[Keys.EMERGENCY_NAME] = next.emergencyContactName
            prefs[Keys.EMERGENCY_NUMBER] = next.emergencyContactNumber
            prefs[Keys.LOW_POWER_ORB] = next.lowPowerOrbMode
            prefs[Keys.OPENROUTER_ENDPOINT] = next.openRouterEndpoint
            prefs[Keys.OPENROUTER_MODEL] = next.openRouterModel
        }
    }

    private fun fromPrefs(prefs: Preferences): JarvisSettings {
        val provider = runCatching {
            AiProvider.valueOf(prefs[Keys.AI_PROVIDER] ?: AiProvider.GEMINI.name)
        }.getOrDefault(AiProvider.GEMINI)
        return JarvisSettings(
            userName = prefs[Keys.USER_NAME] ?: "Sir",
            aiProvider = provider,
            selectedModelId = normalizeModelId(prefs[Keys.MODEL_ID], provider),
            selectedLiveModelId = prefs[Keys.LIVE_MODEL_ID]?.takeIf { it.isNotBlank() }
                ?: normalizeModelId(prefs[Keys.MODEL_ID], provider),
            customAiEndpoint = prefs[Keys.CUSTOM_ENDPOINT]
                ?: "https://api.openai.com/v1/chat/completions",
            customAiModel = prefs[Keys.CUSTOM_MODEL] ?: "gpt-4o-mini",
            voiceProfile = runCatching {
                VoiceProfile.valueOf(prefs[Keys.VOICE_PROFILE] ?: VoiceProfile.CHARON.name)
            }.getOrDefault(VoiceProfile.CHARON),
            speechSpeed = prefs[Keys.SPEECH_SPEED] ?: 1.0f,
            voicePitch = prefs[Keys.VOICE_PITCH] ?: 1.0f,
            speakingVolume = prefs[Keys.SPEAKING_VOLUME] ?: 0.95f,
            language = runCatching {
                AppLanguage.valueOf(prefs[Keys.LANGUAGE] ?: AppLanguage.AUTO.name)
            }.getOrDefault(AppLanguage.AUTO),
            preferredSimSlot = prefs[Keys.PREFERRED_SIM] ?: -1,
            personality = runCatching {
                PersonalityMode.valueOf(prefs[Keys.PERSONALITY] ?: PersonalityMode.JARVIS.name)
            }.getOrDefault(PersonalityMode.JARVIS),
            homeStyle = runCatching {
                HomeScreenStyle.valueOf(prefs[Keys.HOME_STYLE] ?: HomeScreenStyle.ARC_3D.name)
            }.getOrDefault(HomeScreenStyle.ARC_3D),
            themeStyle = runCatching {
                JarvisThemeStyle.valueOf(prefs[Keys.THEME_STYLE] ?: JarvisThemeStyle.ARC_BLUE.name)
            }.getOrDefault(JarvisThemeStyle.ARC_BLUE),
            wakeWordEnabled = prefs[Keys.WAKE_WORD] ?: false,
            handsFreeAutoExecute = prefs[Keys.HANDS_FREE_AUTO] ?: true,
            continuousVoiceMode = prefs[Keys.CONTINUOUS_VOICE] ?: true,
            privacyMode = prefs[Keys.PRIVACY_MODE] ?: true,
            aiMemoryEnabled = prefs[Keys.AI_MEMORY] ?: true,
            accessibilityMasterEnabled = prefs[Keys.ACCESSIBILITY_MASTER] ?: false,
            notificationReaderEnabled = prefs[Keys.NOTIF_READER] ?: false,
            allowedNotificationPackages = prefs[Keys.ALLOWED_NOTIF_PACKAGES]
                ?: setOf("com.whatsapp", "com.google.android.apps.messaging", "org.telegram.messenger"),
            emergencyContactName = prefs[Keys.EMERGENCY_NAME] ?: "",
            emergencyContactNumber = prefs[Keys.EMERGENCY_NUMBER] ?: "",
            lowPowerOrbMode = prefs[Keys.LOW_POWER_ORB] ?: false,
            openRouterEndpoint = prefs[Keys.OPENROUTER_ENDPOINT]
                ?: "https://openrouter.ai/api/v1/chat/completions",
            openRouterModel = prefs[Keys.OPENROUTER_MODEL] ?: "openai/gpt-4o-mini"
        )
    }

    private fun normalizeModelId(raw: String?, provider: AiProvider): String = when (raw) {
        null, "", "gemini-3.8-flash", "gemini-live-native-audio" -> provider.defaultModel
        "gemini-3.5-flash-lite" -> "gemini-2.5-flash-lite"
        "gemini-4-argon" -> "gemini-2.5-pro"
        else -> raw
    }
}
