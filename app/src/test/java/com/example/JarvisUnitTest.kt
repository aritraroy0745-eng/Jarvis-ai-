package com.example

import com.example.ai.GeminiApiRepository
import com.example.model.AppLanguage
import com.example.model.JarvisSettings
import com.example.model.PersonalityMode
import com.example.platform.AppLauncherManager
import com.example.platform.CommandRouter
import com.example.platform.VoiceRecognitionManager
import com.example.service.AdaptiveVadGate
import com.example.service.VoiceprintStore
import com.example.service.WakePhraseMatcher
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.math.PI
import kotlin.math.sin

class JarvisUnitTest {

    @Test
    fun `math evaluator handles precedence parentheses negative numbers and spoken operators`() {
        assertEquals(118.0, CommandRouter.evaluateMath("(25 * 4) + 18")!!, 0.001)
        assertEquals(8.0, CommandRouter.evaluateMath("2^3")!!, 0.001)
        assertEquals(-5.0, CommandRouter.evaluateMath("-10 + 5")!!, 0.001)
        assertEquals(42.0, CommandRouter.evaluateMath("25 plus 17")!!, 0.001)
        assertEquals(40.0, CommandRouter.evaluateMath("10 times 4")!!, 0.001)
        assertNull(CommandRouter.evaluateMath("10 / 0"))
    }

    @Test
    fun `unit converter handles distance weight and temperature`() {
        val kmToMi = CommandRouter.tryUnitConversion("convert 10 km to miles")
        assertNotNull(kmToMi)
        assertTrue(kmToMi!!.contains("6.21"))

        val cToF = CommandRouter.tryUnitConversion("convert 100 c to f")
        assertNotNull(cToF)
        assertTrue(cToF!!.contains("212.00"))

        val kgToLb = CommandRouter.tryUnitConversion("convert 5 kg to lbs")
        assertNotNull(kgToLb)
        assertTrue(kgToLb!!.contains("11.02"))
    }

    @Test
    fun `wake phrase matcher requires Hello JARVIS and rejects unrelated speech`() {
        assertTrue(WakePhraseMatcher.isHelloJarvisPhrase("Hello JARVIS"))
        assertTrue(WakePhraseMatcher.isHelloJarvisPhrase("hello my jarvis"))
        assertTrue(WakePhraseMatcher.isHelloJarvisPhrase("हेलो जार्विस"))
        assertTrue(WakePhraseMatcher.isHelloJarvisPhrase("হ্যালো জার্ভিস"))

        assertFalse(WakePhraseMatcher.isHelloJarvisPhrase("hello siri"))
        assertFalse(WakePhraseMatcher.isHelloJarvisPhrase("jarvis"))
        assertFalse(WakePhraseMatcher.isHelloJarvisPhrase("open youtube and play music"))
        assertFalse(WakePhraseMatcher.isHelloJarvisPhrase(""))
    }

    @Test
    fun `wav encoder writes valid RIFF PCM16 header and payload length`() {
        val pcm = ShortArray(400) { (it * 17).toShort() }
        val wav = WakePhraseMatcher.pcm16ToWav(pcm, 16_000)
        assertEquals(44 + pcm.size * 2, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
    }

    @Test
    fun `adaptive VAD ignores silence and captures voiced burst`() {
        val vad = AdaptiveVadGate(sampleRate = 16_000)
        val quiet = ShortArray(480) { 20 }
        repeat(10) {
            assertNull(vad.feed(quiet, quiet.size))
        }

        // Feed synthetic voiced 500Hz sine burst (~0.75s)
        var captured: ShortArray? = null
        for (block in 0 until 25) {
            val frame = ShortArray(480) { i ->
                val t = (block * 480 + i) / 16000.0
                (sin(2.0 * PI * 500.0 * t) * 8000.0).toInt().toShort()
            }
            val res = vad.feed(frame, frame.size)
            if (res != null) captured = res
        }
        // Feed silence hangover frames so utterance flushes
        repeat(15) {
            val res = vad.feed(quiet, quiet.size)
            if (res != null) captured = res
        }
        assertNotNull(captured)
        assertTrue(captured!!.size >= 16_000 / 2)
    }

    @Test
    fun `voiceprint store matches enrolled sine template and rejects silence`() {
        val tempFile = File.createTempFile("jarvis_vp_test", ".json")
        tempFile.deleteOnExit()
        val store = VoiceprintStore(tempFile)

        val phraseSignal = ShortArray(14_000) { i ->
            val t = i / 16000.0
            (sin(2.0 * PI * 450.0 * t) * 7000.0 + sin(2.0 * PI * 1150.0 * t) * 4000.0).toInt().toShort()
        }
        val count = store.addTemplateFromPcm(phraseSignal)
        assertEquals(1, count)
        assertTrue(store.matches(phraseSignal))

        val silent = ShortArray(14_000) { 0 }
        assertFalse(store.matches(silent))
    }

    @Test
    fun `speech error 11 message explains disconnected service without loop`() {
        val msg = VoiceRecognitionManager.mapSpeechErrorMessage(VoiceRecognitionManager.ERROR_SERVER_DISCONNECTED)
        assertTrue(msg.contains("11"))
        assertTrue(msg.contains("disconnected", ignoreCase = true))
    }

    @Test
    fun `gemini repository resolves keys, sanitizes legacy models, and streams SSE chunks`() = runTest {
        assertEquals("gemini-2.5-flash", GeminiApiRepository.sanitizeModelId("gemini-3.8-flash"))
        assertEquals("gemini-2.5-flash-lite", GeminiApiRepository.sanitizeModelId("gemini-3.5-flash-lite"))
        assertEquals("gemini-2.5-pro", GeminiApiRepository.sanitizeModelId("gemini-4-argon"))

        val ssePayload = buildString {
            appendLine("""data: {"candidates":[{"content":{"parts":[{"text":"Systems "}]}}]}""")
            appendLine()
            appendLine("""data: {"candidates":[{"content":{"parts":[{"text":"online."}]}}]}""")
            appendLine()
            appendLine("data: [DONE]")
        }
        val mockClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                assertEquals("test-key-999", req.header("x-goog-api-key"))
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(ssePayload.toResponseBody("text/event-stream".toMediaType()))
                    .build()
            })
            .build()

        val repo = GeminiApiRepository(
            storedKeyProvider = { "test-key-999" },
            buildConfigKeyProvider = { "MY_GEMINI_API_KEY" },
            client = mockClient
        )
        assertTrue(repo.hasActiveApiKey())

        val chunks = repo.generateChatResponseStream(
            prompt = "Report status",
            settings = JarvisSettings(
                userName = "Alex",
                personality = PersonalityMode.JARVIS,
                language = AppLanguage.ENGLISH
            ),
            memories = emptyList()
        ).toList()

        assertTrue(chunks.isNotEmpty())
        assertTrue(chunks.last().isFinal)
        assertFalse(chunks.last().isPreviewMode)
        assertEquals("Systems online.", chunks.last().accumulatedText)
    }

    @Test
    fun `gemini repository testConnection handles success, HTTP 403, and offline exceptions`() = runTest {
        val okClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"name":"models/gemini-2.5-flash"}""".toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()
        val okRepo = GeminiApiRepository(storedKeyProvider = { "valid-key" }, client = okClient)
        val okStatus = okRepo.testConnection(JarvisSettings())
        assertTrue(okStatus.connected)

        val errClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(403)
                    .message("Forbidden")
                    .body("""{"error":{"message":"API key invalid"}}""".toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()
        val errRepo = GeminiApiRepository(storedKeyProvider = { "bad-key" }, client = errClient)
        val errStatus = errRepo.testConnection(JarvisSettings())
        assertFalse(errStatus.connected)
        assertTrue(errStatus.details.contains("403"))

        val mappedOffline = GeminiApiRepository.mapNetworkException(UnknownHostException("offline"))
        assertTrue(mappedOffline.message!!.contains("No internet connection"))
        val mappedTimeout = GeminiApiRepository.mapNetworkException(SocketTimeoutException("timeout"))
        assertTrue(mappedTimeout.message!!.contains("timed out"))
    }

    @Test
    fun `command router extractors handle English Hindi and Bengali phone control`() {
        assertTrue(CommandRouter.isCodingPageRequest("open coding page"))
        assertTrue(CommandRouter.isCodingPageRequest("কোডিং পেজ ওপেন করো"))
        assertTrue(CommandRouter.isCodingPageRequest("कोडिंग पेज खोलो"))

        val codePrompt = CommandRouter.extractCodingPrompt("write code for binary search in Kotlin", "write code for binary search in kotlin")
        assertNotNull(codePrompt)
        assertEquals("GENERATE", codePrompt!!.second)
        assertTrue(codePrompt.first.contains("binary search"))

        val songYt = CommandRouter.extractSongRequest("Arijit Singh গান অন করো", "arijit singh গান অন করো")
        assertEquals("Arijit Singh" to "youtube", songYt)
        val songSpotify = CommandRouter.extractSongRequest("play Kesariya on spotify", "play kesariya on spotify")
        assertEquals("Kesariya" to "spotify", songSpotify)
        assertNull(CommandRouter.extractSongRequest("open play store", "open play store"))

        assertEquals("weather forecast", CommandRouter.extractWebSearchQuery("weather forecast সার্চ করো", "weather forecast সার্চ করো"))
        assertEquals("Kotlin Coroutines", CommandRouter.extractWebSearchQuery("search Kotlin Coroutines", "search kotlin coroutines"))
        assertEquals("Lo-Fi Beats", CommandRouter.extractYouTubeSearchQuery("search youtube for Lo-Fi Beats", "search youtube for lo-fi beats"))

        assertEquals("Rahul", CommandRouter.extractCallTarget("কল করো Rahul", "কল করো rahul"))
        assertEquals("Mom", CommandRouter.extractCallTarget("Momকে কল করো", "momকে কল করো"))
        assertEquals("Alex", CommandRouter.extractCallTarget("call Alex", "call alex"))

        val wa = CommandRouter.extractWhatsAppRequest("whatsapp Rahul saying Hello", "whatsapp rahul saying hello")
        assertEquals("Rahul" to "Hello", wa)

        assertEquals(300, CommandRouter.extractTimerSeconds("set timer for 5 minutes"))
        assertEquals(45, CommandRouter.extractTimerSeconds("45 সেকেন্ড টাইমার"))

        assertEquals("WhatsApp", CommandRouter.extractAppLaunchTarget("WhatsApp খোলো", "whatsapp খোলো"))
        assertEquals("play store app", CommandRouter.extractAppLaunchTarget("open play store app", "open play store app"))
        assertEquals("play store", AppLauncherManager.normalizeAppQuery("play store app"))
        assertEquals("হোয়াটসঅ্যাপ", AppLauncherManager.normalizeAppQuery("হোয়াটসঅ্যাপ অ্যাপটি"))

        assertEquals("Play Store" to "Minecraft", CommandRouter.extractAppSearchRequest("search Minecraft on Play Store", "search minecraft on play store"))
        assertEquals("Amazon" to "wireless mouse", CommandRouter.extractAppSearchRequest("Amazon এ wireless mouse সার্চ করো", "amazon এ wireless mouse সার্চ করো"))
        assertTrue(CommandRouter.isContextualCodingCommand("একটা ক্যালকুলেটর অ্যাপ বানাও"))
        assertTrue(CommandRouter.isContextualCodingCommand("build a weather dashboard html page"))
    }

    @Test
    fun `multi-provider key inference, Groq and Claude routing, and action tag extraction work accurately`() = runTest {
        assertEquals(com.example.model.AiProvider.GEMINI, com.example.ai.ProviderProtocol.inferProviderFromKey("AIzaSyTest123"))
        assertEquals(com.example.model.AiProvider.GROQ, com.example.ai.ProviderProtocol.inferProviderFromKey("gsk_test123"))
        assertEquals(com.example.model.AiProvider.CLAUDE, com.example.ai.ProviderProtocol.inferProviderFromKey("sk-ant-api03-test"))
        assertEquals(com.example.model.AiProvider.OPENROUTER, com.example.ai.ProviderProtocol.inferProviderFromKey("sk-or-v1-abc"))
        assertEquals(com.example.model.AiProvider.OPENAI, com.example.ai.ProviderProtocol.inferProviderFromKey("sk-proj-abc"))

        val (cleanReply, tags) = GeminiApiRepository.extractActionTags(
            "Opening your calculator studio now.\n[ACTION:OPEN_APP|WhatsApp]\n[ACTION:YOUTUBE|lofi beats]"
        )
        assertEquals("Opening your calculator studio now.", cleanReply)
        assertEquals(2, tags.size)
        assertEquals("OPEN_APP" to "WhatsApp", tags[0])
        assertEquals("YOUTUBE" to "lofi beats", tags[1])

        // Verify Groq OpenAI-compatible SSE stream
        val groqSse = buildString {
            appendLine("""data: {"choices":[{"delta":{"content":"Groq "}}]}""")
            appendLine("""data: {"choices":[{"delta":{"content":"ready."}}]}""")
            appendLine("data: [DONE]")
        }
        val groqClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                assertEquals("Bearer gsk_test999", req.header("Authorization"))
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(groqSse.toResponseBody("text/event-stream".toMediaType()))
                    .build()
            })
            .build()
        val groqRepo = GeminiApiRepository(
            storedKeyProvider = { "" },
            providerKeyLookup = { p -> if (p == com.example.model.AiProvider.GROQ) "gsk_test999" else "" },
            client = groqClient
        )
        val groqChunks = groqRepo.generateChatResponseStream(
            prompt = "Hello",
            settings = JarvisSettings(aiProvider = com.example.model.AiProvider.GROQ, selectedModelId = "llama-3.3-70b-versatile"),
            memories = emptyList()
        ).toList()
        assertEquals("Groq ready.", groqChunks.last().accumulatedText)

        // Verify Anthropic Claude message endpoint headers
        val claudeJson = """{"content":[{"type":"text","text":"Claude online."}]}"""
        val claudeClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                assertEquals("sk-ant-test", req.header("x-api-key"))
                assertEquals("2023-06-01", req.header("anthropic-version"))
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(claudeJson.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()
        val claudeRepo = GeminiApiRepository(
            storedKeyProvider = { "" },
            providerKeyLookup = { p -> if (p == com.example.model.AiProvider.CLAUDE) "sk-ant-test" else "" },
            client = claudeClient
        )
        val claudeStatus = claudeRepo.testConnection(
            JarvisSettings(aiProvider = com.example.model.AiProvider.CLAUDE, selectedModelId = "claude-sonnet-4-20250514")
        )
        assertTrue(claudeStatus.connected)
    }

    @Test
    fun `male and female voice profiles and speech sanitization stay consistent`() {
        val males = com.example.model.VoiceProfile.entries.filter { it.isMale }
        val females = com.example.model.VoiceProfile.entries.filter { !it.isMale }
        assertEquals(3, males.size)
        assertEquals(3, females.size)

        val cleaned = VoiceRecognitionManager.sanitizeForSpeech(
            "**Here** is your code:\n```kotlin\nprintln(1)\n```\n[ACTION:CODE|calc]"
        )
        assertFalse(cleaned.contains("ACTION:"))
        assertFalse(cleaned.contains("**"))
        assertTrue(cleaned.contains("Code generated on screen"))
    }

    @Test
    fun `vision HUD parser extracts normalized bounding boxes and cleans text`() {
        val raw = """
            Detected a laptop and a coffee mug on the wooden desk.
            [BOX|Laptop|120,240,850,760]
            [BOX|Coffee Mug|680,450,890,690]
        """.trimIndent()
        val parsed = com.example.ui.screens.VisionHudParser.parse(raw)
        assertEquals("Detected a laptop and a coffee mug on the wooden desk.", parsed.cleanDisplayText)
        assertEquals(2, parsed.boxes.size)
        assertEquals("Laptop", parsed.boxes[0].label)
        assertEquals(0.12f, parsed.boxes[0].leftNorm, 0.001f)
        assertEquals(0.24f, parsed.boxes[0].topNorm, 0.001f)
        assertEquals(0.85f, parsed.boxes[0].rightNorm, 0.001f)
        assertEquals(0.76f, parsed.boxes[0].bottomNorm, 0.001f)
    }

    @Test
    fun `screen share and camera HUD scanner commands route across English and Bengali`() {
        assertEquals("START" to "", CommandRouter.extractScreenShareCommand("share my screen", "share my screen"))
        assertEquals("START" to "", CommandRouter.extractScreenShareCommand("স্ক্রিন শেয়ার করো", "স্ক্রিন শেয়ার করো"))
        assertEquals("STOP" to "", CommandRouter.extractScreenShareCommand("stop screen share", "stop screen share"))

        val analyzeEn = CommandRouter.extractScreenShareCommand("what is on my screen", "what is on my screen")
        assertNotNull(analyzeEn)
        assertEquals("ANALYZE", analyzeEn!!.first)

        val analyzeBn = CommandRouter.extractScreenShareCommand("আমার স্ক্রিন দেখো", "আমার স্ক্রিন দেখো")
        assertNotNull(analyzeBn)
        assertEquals("ANALYZE", analyzeBn!!.first)

        assertNotNull(CommandRouter.extractCameraScanCommand("scan camera", "scan camera"))
        assertNotNull(CommandRouter.extractCameraScanCommand("ক্যামেরা স্ক্যান করো", "ক্যামেরা স্ক্যান করো"))
    }
}

