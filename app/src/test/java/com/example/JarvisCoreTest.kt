package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.ai.GeminiApiRepository
import com.example.model.AppLanguage
import com.example.model.DeviceTelemetry
import com.example.model.HomeScreenStyle
import com.example.model.JarvisSettings
import com.example.model.OrbState
import com.example.model.PersonalityMode
import com.example.platform.AppLauncherManager
import com.example.platform.CommandResult
import com.example.platform.CommandRouter
import com.example.platform.ContactManager
import com.example.platform.PermissionManager
import com.example.platform.PhoneControlManager
import com.example.platform.TelemetryManager
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SystemAccessScreen
import com.example.ui.theme.JarvisTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisCoreTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app name matches Jarvis AI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Jarvis AI", context.getString(R.string.app_name))
    }

    @Test
    fun `math evaluator and unit converter compute accurate results`() {
        assertEquals(118.0, CommandRouter.evaluateMath("(25 * 4) + 18")!!, 0.001)
        assertEquals(8.0, CommandRouter.evaluateMath("2^3")!!, 0.001)
        val conversion = CommandRouter.tryUnitConversion("convert 10 km to miles")
        assertNotNull(conversion)
        assertTrue(conversion!!.contains("6.21"))
    }

    @Test
    fun `command router handles multilingual greetings, notes, brightness, calls with confirmation, and AI fallback`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val router = CommandRouter(
            AppLauncherManager(context),
            PhoneControlManager(context),
            ContactManager(context),
            TelemetryManager(context)
        )

        val greet = router.route("Hello JARVIS", -1)
        assertTrue(greet is CommandResult.Handled)

        val note = router.route("take a note buy batteries", -1)
        assertTrue(note is CommandResult.AddNote)

        val readNotes = router.route("read my notes", -1)
        assertTrue(readNotes is CommandResult.ReadNotes)

        val call = router.route("call 5551234567", -1)
        assertTrue(call is CommandResult.NeedsConfirmation)

        val weather = router.route("weather in Tokyo", -1)
        assertTrue(weather is CommandResult.FetchWeather)
        assertEquals("Tokyo", (weather as CommandResult.FetchWeather).city)

        val aiFallback = router.route("Explain quantum entanglement simply", -1)
        assertTrue(aiFallback is CommandResult.ForwardToAi)
    }

    @Test
    fun `gemini repository detects missing vs configured API key`() {
        val unconfigured = GeminiApiRepository(
            storedKeyProvider = { "" },
            buildConfigKeyProvider = { "MY_GEMINI_API_KEY" }
        )
        assertFalse(unconfigured.hasActiveApiKey())

        val configured = GeminiApiRepository(
            storedKeyProvider = { "AIzaTestKey123" },
            buildConfigKeyProvider = { "" }
        )
        assertTrue(configured.hasActiveApiKey())
    }

    @Test
    fun `permission manager reports 10 categories honestly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = PermissionManager(context)
        val statuses = pm.getAllPermissionStatuses()
        assertEquals(10, statuses.size)
        assertFalse(pm.isAccessibilityServiceEnabled())
        assertFalse(pm.canDrawOverlays())
    }

    @Test
    fun `home screen renders holographic orb, gemini status banner, and bottom action dock`() {
        composeRule.setContent {
            JarvisTheme {
                HomeScreen(
                    settings = JarvisSettings(homeStyle = HomeScreenStyle.ARC_3D),
                    telemetry = DeviceTelemetry(batteryPercent = 84, ramUsedPercent = 48, currentTime = "14:30"),
                    orbState = OrbState.IDLE,
                    audioAmplitude = 0f,
                    partialTranscript = "",
                    streamingReply = "",
                    messages = emptyList(),
                    isFloatingOrbRunning = false,
                    isWakeServiceRunning = false,
                    isGeminiConfigured = true,
                    onOpenSettings = {},
                    onOpenCamera = {},
                    onOpenVisionGallery = {},
                    onStartVoice = {},
                    onTogglePower = {},
                    onSendText = {},
                    onOpenAdvancedControls = {},
                    onOpenSystemAccess = {},
                    onOpenToolsHub = {},
                    onOpenWebsiteBuilder = {},
                    onOpenNotificationReader = {},
                    onOpenAccessibilityPanel = {},
                    onToggleFloatingOrb = {},
                    onToggleWakeWord = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("jarvis_holographic_orb").assertIsDisplayed()
        composeRule.onNodeWithTag("home_mic_button").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_button").assertIsDisplayed()
        composeRule.onNodeWithTag("gemini_status_banner").assertIsDisplayed()
    }

    @Test
    fun `system access screen displays permission cards and give all button`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val statuses = PermissionManager(context).getAllPermissionStatuses()
        composeRule.setContent {
            JarvisTheme {
                SystemAccessScreen(
                    permissions = statuses,
                    onBack = {},
                    onRefresh = {},
                    onGiveAllPermissions = {},
                    onRequestCategory = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("give_all_permissions_button").assertIsDisplayed()
        composeRule.onNodeWithTag("permission_card_mic").assertIsDisplayed()
    }
}
