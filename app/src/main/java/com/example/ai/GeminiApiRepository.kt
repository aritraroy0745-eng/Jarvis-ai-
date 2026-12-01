package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import com.example.BuildConfig
import com.example.model.AiMemoryItem
import com.example.model.AiProvider
import com.example.model.ChatMessage
import com.example.model.JarvisSettings
import com.example.service.WakePhraseMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Multi-provider AI repository supporting Google Gemini, Groq, Anthropic Claude, OpenAI,
 * OpenRouter, and Custom/Antigravity OpenAI-compatible APIs via Android Keystore vault.
 */
class GeminiApiRepository(
    private val storedKeyProvider: () -> String,
    private val providerKeyLookup: (AiProvider) -> String = { p ->
        if (p == AiProvider.GEMINI) storedKeyProvider() else ""
    },
    private val buildConfigKeyProvider: () -> String = { BuildConfig.GEMINI_API_KEY },
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val client: OkHttpClient = defaultHttpClient()
) : AiRepository {

    override fun hasActiveApiKey(): Boolean {
        if (resolveApiKey(AiProvider.GEMINI).isNotBlank()) return true
        return AiProvider.entries.any { resolveApiKey(it).isNotBlank() }
    }

    override fun hasActiveKeyFor(settings: JarvisSettings): Boolean =
        resolveApiKey(settings.aiProvider).isNotBlank() || hasActiveApiKey()

    fun resolveApiKey(provider: AiProvider = AiProvider.GEMINI): String {
        val perProvider = providerKeyLookup(provider).trim()
        if (perProvider.isNotBlank() && perProvider != PLACEHOLDER_KEY) return perProvider
        if (provider == AiProvider.GEMINI) {
            val legacy = storedKeyProvider().trim()
            if (legacy.isNotBlank() && legacy != PLACEHOLDER_KEY) return legacy
            val fromBuild = buildConfigKeyProvider().trim()
            if (fromBuild.isNotBlank() && fromBuild != PLACEHOLDER_KEY) return fromBuild
        }
        return ""
    }

    /** Picks active provider key, falling back to any other configured provider if the chosen slot is empty. */
    private fun resolveProviderAndKey(settings: JarvisSettings): Pair<AiProvider, String> {
        val preferred = settings.aiProvider
        val preferredKey = resolveApiKey(preferred)
        if (preferredKey.isNotBlank()) return preferred to preferredKey

        for (candidate in AiProvider.entries) {
            val k = resolveApiKey(candidate)
            if (k.isNotBlank()) return candidate to k
        }
        return preferred to ""
    }

    override fun generateChatResponseStream(
        prompt: String,
        settings: JarvisSettings,
        memories: List<AiMemoryItem>,
        recentHistory: List<ChatMessage>,
        actionSystemHint: String
    ): Flow<AiStreamChunk> = flow {
        val (provider, apiKey) = resolveProviderAndKey(settings)
        if (apiKey.isBlank()) {
            throw IllegalStateException(
                "No AI API key configured. Open Settings → AI Provider Hub to save a Gemini, Groq, Claude, OpenAI, or OpenRouter key."
            )
        }

        val systemText = buildSystemPrompt(settings, memories, actionSystemHint)
        when (provider) {
            AiProvider.GEMINI -> streamGeminiChat(prompt, settings, recentHistory, systemText, apiKey)
            AiProvider.CLAUDE -> streamClaudeChat(prompt, settings, recentHistory, systemText, apiKey)
            AiProvider.GROQ, AiProvider.OPENAI, AiProvider.OPENROUTER, AiProvider.CUSTOM ->
                streamOpenAiCompatibleChat(provider, prompt, settings, recentHistory, systemText, apiKey)
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun FlowCollector<AiStreamChunk>.streamGeminiChat(
        prompt: String,
        settings: JarvisSettings,
        recentHistory: List<ChatMessage>,
        systemText: String,
        apiKey: String
    ) {
        val model = ProviderProtocol.resolveModel(AiProvider.GEMINI, settings)
        val url = "$baseUrl/models/$model:streamGenerateContent?alt=sse"
        val bodyJson = ProviderProtocol.toJson(buildGeminiChatPayload(prompt, recentHistory, systemText))

        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(ProviderProtocol.JSON_MEDIA))
            .build()

        val accumulated = StringBuilder()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty()
                throw IOException(formatHttpError(response.code, errBody, AiProvider.GEMINI))
            }
            val source = response.body?.source() ?: throw IOException("Empty response from Gemini API.")
            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val jsonPart = line.removePrefix("data:").trim()
                if (jsonPart.isEmpty() || jsonPart == "[DONE]") continue
                val textChunk = extractCandidateText(jsonPart)
                if (textChunk.isNotEmpty()) {
                    accumulated.append(textChunk)
                    emit(AiStreamChunk(accumulatedText = accumulated.toString(), isFinal = false))
                }
            }
        }
        val finalOutput = accumulated.toString().trim()
        if (finalOutput.isEmpty()) throw IOException("Gemini returned an empty response.")
        emit(AiStreamChunk(accumulatedText = finalOutput, isFinal = true))
    }

    private suspend fun FlowCollector<AiStreamChunk>.streamOpenAiCompatibleChat(
        provider: AiProvider,
        prompt: String,
        settings: JarvisSettings,
        recentHistory: List<ChatMessage>,
        systemText: String,
        apiKey: String
    ) {
        val endpoint = ProviderProtocol.resolveEndpoint(provider, settings)
        val model = ProviderProtocol.resolveModel(provider, settings)
        val messages = ProviderProtocol.buildOpenAiMessages(systemText, prompt, recentHistory)
        val payload = mapOf(
            "model" to model,
            "messages" to messages,
            "temperature" to 0.7,
            "max_tokens" to 2048,
            "stream" to true
        )
        val builder = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
        if (provider == AiProvider.OPENROUTER) {
            builder.addHeader("HTTP-Referer", "https://jarvis-ai.local")
            builder.addHeader("X-Title", "JARVIS AI Android")
        }
        val accumulated = StringBuilder()
        client.newCall(builder.post(ProviderProtocol.toJson(payload).toRequestBody(ProviderProtocol.JSON_MEDIA)).build())
            .execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty()
                    throw IOException(formatHttpError(resp.code, err, provider))
                }
                val contentType = (resp.header("Content-Type") ?: resp.body?.contentType()?.toString()).orEmpty()
                if (!contentType.contains("event-stream", ignoreCase = true)) {
                    val raw = resp.body?.string().orEmpty()
                    if (raw.trimStart().startsWith("data:")) {
                        raw.lineSequence().forEach { line ->
                            if (line.startsWith("data:")) {
                                val part = line.removePrefix("data:").trim()
                                if (part.isNotEmpty() && part != "[DONE]") {
                                    val chunk = ProviderProtocol.extractOpenAiContent(part)
                                    if (chunk.isNotEmpty()) accumulated.append(chunk)
                                }
                            }
                        }
                    } else {
                        val single = ProviderProtocol.extractOpenAiContent(raw).trim()
                        if (single.isNotEmpty()) {
                            accumulated.append(single)
                        }
                    }
                } else {
                    val source = resp.body?.source() ?: throw IOException("Empty stream from ${provider.displayName}.")
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val part = line.removePrefix("data:").trim()
                        if (part.isEmpty() || part == "[DONE]") continue
                        val chunk = ProviderProtocol.extractOpenAiContent(part)
                        if (chunk.isNotEmpty()) {
                            accumulated.append(chunk)
                            emit(AiStreamChunk(accumulatedText = accumulated.toString(), isFinal = false))
                        }
                    }
                }
            }
        val finalOutput = accumulated.toString().trim()
        if (finalOutput.isEmpty()) throw IOException("${provider.displayName} returned an empty response.")
        emit(AiStreamChunk(accumulatedText = finalOutput, isFinal = true))
    }

    private suspend fun FlowCollector<AiStreamChunk>.streamClaudeChat(
        prompt: String,
        settings: JarvisSettings,
        recentHistory: List<ChatMessage>,
        systemText: String,
        apiKey: String
    ) {
        val endpoint = ProviderProtocol.resolveEndpoint(AiProvider.CLAUDE, settings)
        val model = ProviderProtocol.resolveModel(AiProvider.CLAUDE, settings)
        val messages = mutableListOf<Map<String, Any?>>()
        recentHistory.takeLast(8).forEach { msg ->
            if (msg.text.isNotBlank()) {
                messages.add(mapOf("role" to if (msg.isUser) "user" else "assistant", "content" to msg.text))
            }
        }
        messages.add(mapOf("role" to "user", "content" to prompt))
        val payload = mapOf(
            "model" to model,
            "max_tokens" to 2048,
            "system" to systemText,
            "messages" to messages,
            "stream" to true
        )
        val req = Request.Builder()
            .url(endpoint)
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(ProviderProtocol.toJson(payload).toRequestBody(ProviderProtocol.JSON_MEDIA))
            .build()
        val accumulated = StringBuilder()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException(formatHttpError(resp.code, resp.body?.string().orEmpty(), AiProvider.CLAUDE))
            }
            val source = resp.body?.source() ?: throw IOException("Empty stream from Claude.")
            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val part = line.removePrefix("data:").trim()
                if (part.isEmpty()) continue
                val deltaText = ProviderProtocol.extractClaudeContent(part)
                if (deltaText.isNotEmpty()) {
                    accumulated.append(deltaText)
                    emit(AiStreamChunk(accumulatedText = accumulated.toString(), isFinal = false))
                }
            }
        }
        val finalOutput = accumulated.toString().trim()
        if (finalOutput.isEmpty()) throw IOException("Claude returned an empty response.")
        emit(AiStreamChunk(accumulatedText = finalOutput, isFinal = true))
    }

    override suspend fun analyzeImage(
        bitmap: Bitmap?,
        prompt: String,
        settings: JarvisSettings
    ): Result<String> = withContext(Dispatchers.IO) {
        if (bitmap == null) return@withContext Result.failure(IllegalArgumentException("No image captured."))
        val (provider, apiKey) = resolveProviderAndKey(settings)
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Save an AI API key in Settings for Vision analysis."))
        }
        try {
            val encodedImage = encodeBitmapAsJpegBase64(bitmap)
            val cleanPrompt = prompt.ifBlank { "Describe this image clearly and read any visible text." }
            val instruction = "${settings.personality.systemInstruction} ${ProviderProtocol.languageDirective(settings.language)}"
            when (provider) {
                AiProvider.GEMINI -> {
                    val payload = mapOf(
                        "systemInstruction" to mapOf("parts" to listOf(mapOf("text" to instruction))),
                        "contents" to listOf(
                            mapOf(
                                "role" to "user",
                                "parts" to listOf(
                                    mapOf("text" to cleanPrompt),
                                    mapOf("inlineData" to mapOf("mimeType" to "image/jpeg", "data" to encodedImage))
                                )
                            )
                        )
                    )
                    executeGeminiGenerateContent(ProviderProtocol.resolveModel(provider, settings), apiKey, payload)
                }
                AiProvider.CLAUDE -> {
                    val content = listOf(
                        mapOf(
                            "type" to "image",
                            "source" to mapOf("type" to "base64", "media_type" to "image/jpeg", "data" to encodedImage)
                        ),
                        mapOf("type" to "text", "text" to cleanPrompt)
                    )
                    ProviderProtocol.executeClaudeMessages(
                        client,
                        ProviderProtocol.resolveEndpoint(provider, settings),
                        apiKey,
                        ProviderProtocol.resolveModel(provider, settings),
                        instruction,
                        content
                    )
                }
                else -> {
                    val messages = ProviderProtocol.buildOpenAiMessages(instruction, cleanPrompt, emptyList(), encodedImage)
                    ProviderProtocol.executeOpenAiChat(
                        client,
                        ProviderProtocol.resolveEndpoint(provider, settings),
                        apiKey,
                        ProviderProtocol.resolveModel(provider, settings),
                        messages,
                        provider
                    )
                }
            }
        } catch (e: Exception) {
            Result.failure(mapNetworkException(e))
        }
    }

    override suspend fun analyzeAudio(
        wavBytes: ByteArray,
        prompt: String,
        settings: JarvisSettings
    ): Result<String> = withContext(Dispatchers.IO) {
        val geminiKey = resolveApiKey(AiProvider.GEMINI)
        if (geminiKey.isBlank()) {
            val (provider, apiKey) = resolveProviderAndKey(settings)
            if (apiKey.isNotBlank() && (provider == AiProvider.GROQ || provider == AiProvider.OPENAI)) {
                val transcript = ProviderProtocol.transcribeWhisperAudio(client, provider, apiKey, wavBytes)
                if (!transcript.isNullOrBlank()) return@withContext Result.success(transcript)
            }
            return@withContext Result.failure(IllegalStateException("Gemini, Groq, or OpenAI key needed for audio analysis."))
        }
        if (wavBytes.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Audio clip is empty."))
        try {
            val encodedAudio = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
            val model = sanitizeModelId(settings.selectedModelId)
            val instruction = "${settings.personality.systemInstruction} ${ProviderProtocol.languageDirective(settings.language)}"
            val payload = mapOf(
                "systemInstruction" to mapOf("parts" to listOf(mapOf("text" to instruction))),
                "contents" to listOf(
                    mapOf(
                        "role" to "user",
                        "parts" to listOf(
                            mapOf("text" to prompt),
                            mapOf("inlineData" to mapOf("mimeType" to "audio/wav", "data" to encodedAudio))
                        )
                    )
                )
            )
            executeGeminiGenerateContent(model, geminiKey, payload)
        } catch (e: Exception) {
            Result.failure(mapNetworkException(e))
        }
    }

    override suspend fun verifyWakePhraseAudio(
        wavBytes: ByteArray,
        preferredProvider: AiProvider
    ): Boolean? = withContext(Dispatchers.IO) {
        if (wavBytes.size < 1024) return@withContext null

        // Try Gemini audio spotter if key exists
        val geminiKey = resolveApiKey(AiProvider.GEMINI)
        if (geminiKey.isNotBlank()) {
            val matched = runCatching {
                val encodedAudio = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
                val payload = mapOf(
                    "contents" to listOf(
                        mapOf(
                            "role" to "user",
                            "parts" to listOf(
                                mapOf(
                                    "text" to "Listen carefully to this short audio clip. Reply with ONLY 'YES' if the speaker says 'Hello Jarvis' (or 'Hi Jarvis' / 'Hey Jarvis' / 'হ্যালো জার্ভিস' / 'हेलो जार्विस'). Reply 'NO' for unrelated words, silence, or noise."
                                ),
                                mapOf("inlineData" to mapOf("mimeType" to "audio/wav", "data" to encodedAudio))
                            )
                        )
                    ),
                    "generationConfig" to mapOf("temperature" to 0.0, "maxOutputTokens" to 8)
                )
                executeGeminiGenerateContent("gemini-2.5-flash-lite", geminiKey, payload)
                    .getOrNull()?.trim()?.uppercase()?.startsWith("YES")
            }.getOrNull()
            if (matched != null) return@withContext matched
        }

        // Fall back to Groq / OpenAI Whisper transcription if configured
        for (p in listOf(preferredProvider, AiProvider.GROQ, AiProvider.OPENAI).distinct()) {
            val key = resolveApiKey(p)
            if (key.isNotBlank() && (p == AiProvider.GROQ || p == AiProvider.OPENAI)) {
                val transcript = ProviderProtocol.transcribeWhisperAudio(client, p, key, wavBytes)
                if (!transcript.isNullOrBlank()) {
                    return@withContext WakePhraseMatcher.isHelloJarvisPhrase(transcript)
                }
            }
        }
        null
    }

    override suspend fun generateWebsite(
        siteType: String,
        requirements: String,
        settings: JarvisSettings,
        openRouterApiKey: String
    ): Result<GeneratedWebsiteBundle> = withContext(Dispatchers.IO) {
        val (provider, activeKey) = resolveProviderAndKey(settings)
        val fallbackOrKey = activeKey.ifBlank { openRouterApiKey.trim() }
        val effectiveProvider = if (activeKey.isBlank() && openRouterApiKey.isNotBlank()) AiProvider.OPENROUTER else provider

        if (fallbackOrKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Save any AI provider key in Settings to generate complete websites or web apps.")
            )
        }

        val cleanType = siteType.trim().ifBlank { "Modern Futuristic App" }
        val genPrompt = "Build a complete, responsive, interactive HTML5 web app/website for '$cleanType'. Requirements: $requirements. " +
            "Return ONLY raw valid JSON with keys: html, css, js. Put complete HTML5 content in html referencing styles.css and app.js."

        return@withContext try {
            val rawResult: Result<String> = when (effectiveProvider) {
                AiProvider.GEMINI -> {
                    val payload = mapOf(
                        "contents" to listOf(mapOf("role" to "user", "parts" to listOf(mapOf("text" to genPrompt)))),
                        "generationConfig" to mapOf("responseMimeType" to "application/json")
                    )
                    executeGeminiGenerateContent(ProviderProtocol.resolveModel(AiProvider.GEMINI, settings), fallbackOrKey, payload)
                }
                AiProvider.CLAUDE -> ProviderProtocol.executeClaudeMessages(
                    client,
                    ProviderProtocol.resolveEndpoint(AiProvider.CLAUDE, settings),
                    fallbackOrKey,
                    ProviderProtocol.resolveModel(AiProvider.CLAUDE, settings),
                    "Return ONLY valid JSON with keys html, css, js. No markdown fences.",
                    genPrompt
                )
                else -> {
                    val messages = ProviderProtocol.buildOpenAiMessages(
                        "Return ONLY valid JSON with keys html, css, js. No markdown fences.",
                        genPrompt,
                        emptyList()
                    )
                    ProviderProtocol.executeOpenAiChat(
                        client,
                        ProviderProtocol.resolveEndpoint(effectiveProvider, settings),
                        fallbackOrKey,
                        ProviderProtocol.resolveModel(effectiveProvider, settings),
                        messages,
                        effectiveProvider,
                        maxTokens = 4096
                    )
                }
            }
            rawResult.map { txt ->
                val parsed = ProviderProtocol.parseJson(ProviderProtocol.stripMarkdownFence(txt)) ?: emptyMap()
                GeneratedWebsiteBundle(
                    projectName = cleanType,
                    html = parsed["html"]?.toString().orEmpty(),
                    css = parsed["css"]?.toString().orEmpty(),
                    js = parsed["js"]?.toString().orEmpty(),
                    summary = "Generated with ${effectiveProvider.displayName} (${ProviderProtocol.resolveModel(effectiveProvider, settings)}).",
                    isPreviewMode = false
                )
            }
        } catch (e: Exception) {
            Result.failure(mapNetworkException(e))
        }
    }

    override suspend fun assistWithCode(
        codeOrPrompt: String,
        mode: String,
        settings: JarvisSettings
    ): Result<String> = withContext(Dispatchers.IO) {
        val (provider, apiKey) = resolveProviderAndKey(settings)
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Save any AI provider key in Settings for Coding Studio.")
            )
        }
        val promptText = when (mode.uppercase()) {
            "EXPLAIN" -> "Explain and debug this code clearly, listing bugs and fixes:\n\n$codeOrPrompt"
            "WEB_BUNDLE" -> "Generate a complete self-contained single-file HTML5/CSS/JS interactive web app inside a single ```html code block for:\n\n$codeOrPrompt"
            else -> "Write clean, complete, production-ready code for this app/feature request. Provide full code clearly:\n\n$codeOrPrompt"
        }
        return@withContext try {
            when (provider) {
                AiProvider.GEMINI -> {
                    val payload = mapOf(
                        "contents" to listOf(mapOf("role" to "user", "parts" to listOf(mapOf("text" to promptText))))
                    )
                    executeGeminiGenerateContent(ProviderProtocol.resolveModel(provider, settings), apiKey, payload)
                }
                AiProvider.CLAUDE -> ProviderProtocol.executeClaudeMessages(
                    client,
                    ProviderProtocol.resolveEndpoint(provider, settings),
                    apiKey,
                    ProviderProtocol.resolveModel(provider, settings),
                    "You are an expert Android, Kotlin, Web, and multi-language software architect inside JARVIS Coding Studio.",
                    promptText,
                    maxTokens = 4096
                )
                else -> {
                    val messages = ProviderProtocol.buildOpenAiMessages(
                        "You are an expert Android, Kotlin, Web, and multi-language software architect inside JARVIS Coding Studio.",
                        promptText,
                        emptyList()
                    )
                    ProviderProtocol.executeOpenAiChat(
                        client,
                        ProviderProtocol.resolveEndpoint(provider, settings),
                        apiKey,
                        ProviderProtocol.resolveModel(provider, settings),
                        messages,
                        provider,
                        maxTokens = 4096
                    )
                }
            }
        } catch (e: Exception) {
            Result.failure(mapNetworkException(e))
        }
    }

    override suspend fun testConnection(settings: JarvisSettings): ConnectionCheckResult = withContext(Dispatchers.IO) {
        val provider = settings.aiProvider
        val apiKey = resolveApiKey(provider)
        if (apiKey.isBlank()) {
            return@withContext ConnectionCheckResult(
                connected = false,
                statusLabel = "${provider.displayName} Key Missing",
                details = "Enter your ${provider.displayName} API key (${provider.keyHint}) above and tap Save Encrypted."
            )
        }
        val model = ProviderProtocol.resolveModel(provider, settings)
        val started = System.currentTimeMillis()
        try {
            when (provider) {
                AiProvider.GEMINI -> {
                    val request = Request.Builder()
                        .url("$baseUrl/models/$model")
                        .addHeader("x-goog-api-key", apiKey)
                        .get()
                        .build()
                    client.newCall(request).execute().use { resp ->
                        val elapsed = System.currentTimeMillis() - started
                        val body = resp.body?.string().orEmpty()
                        if (resp.isSuccessful) {
                            ConnectionCheckResult(true, "Gemini Online (${elapsed}ms)", "Connected to Google Gemini ($model).")
                        } else {
                            ConnectionCheckResult(false, "API Error (HTTP ${resp.code})", formatHttpError(resp.code, body, provider))
                        }
                    }
                }
                AiProvider.CLAUDE -> {
                    val res = ProviderProtocol.executeClaudeMessages(
                        client,
                        ProviderProtocol.resolveEndpoint(provider, settings),
                        apiKey,
                        model,
                        "Reply with OK",
                        "Ping",
                        maxTokens = 8
                    )
                    val elapsed = System.currentTimeMillis() - started
                    res.fold(
                        onSuccess = { ConnectionCheckResult(true, "Claude Online (${elapsed}ms)", "Connected to Anthropic ($model).") },
                        onFailure = { ConnectionCheckResult(false, "Claude Error", it.localizedMessage ?: "Failed") }
                    )
                }
                else -> {
                    val res = ProviderProtocol.executeOpenAiChat(
                        client,
                        ProviderProtocol.resolveEndpoint(provider, settings),
                        apiKey,
                        model,
                        listOf(mapOf("role" to "user", "content" to "Reply OK")),
                        provider,
                        maxTokens = 8
                    )
                    val elapsed = System.currentTimeMillis() - started
                    res.fold(
                        onSuccess = { ConnectionCheckResult(true, "${provider.displayName} Online (${elapsed}ms)", "Connected to ${provider.displayName} ($model).") },
                        onFailure = { ConnectionCheckResult(false, "${provider.displayName} Error", it.localizedMessage ?: "Failed") }
                    )
                }
            }
        } catch (e: Exception) {
            val mapped = mapNetworkException(e)
            ConnectionCheckResult(false, "Connection Failed", mapped.message ?: "Unable to reach ${provider.displayName}.")
        }
    }

    private fun executeGeminiGenerateContent(
        model: String,
        apiKey: String,
        payload: Map<String, Any?>
    ): Result<String> {
        val request = Request.Builder()
            .url("$baseUrl/models/$model:generateContent")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(ProviderProtocol.toJson(payload).toRequestBody(ProviderProtocol.JSON_MEDIA))
            .build()
        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return Result.failure(IOException(formatHttpError(resp.code, raw, AiProvider.GEMINI)))
            }
            val text = extractCandidateText(raw).trim()
            return if (text.isNotEmpty()) Result.success(text)
            else Result.failure(IOException("Gemini returned no text output."))
        }
    }

    private fun buildSystemPrompt(
        settings: JarvisSettings,
        memories: List<AiMemoryItem>,
        actionSystemHint: String
    ): String {
        val userName = settings.userName.ifBlank { "Sir" }
        val memoryBlock = if (settings.aiMemoryEnabled && memories.isNotEmpty()) {
            "\nUser saved memories:\n" + memories.take(8).joinToString("\n") { "- ${it.title}: ${it.content}" }
        } else ""
        return buildString {
            append(settings.personality.systemInstruction)
            append(" Address the user as $userName naturally.")
            append(" ")
            append(ProviderProtocol.languageDirective(settings.language))
            append(" Keep voice replies crisp, helpful, and natural unless code/detail is requested.")
            if (actionSystemHint.isNotBlank()) {
                append("\n").append(actionSystemHint)
            }
            append(memoryBlock)
        }
    }

    private fun buildGeminiChatPayload(
        prompt: String,
        recentHistory: List<ChatMessage>,
        systemText: String
    ): Map<String, Any?> {
        val contents = mutableListOf<Map<String, Any?>>()
        recentHistory.takeLast(8).forEach { msg ->
            if (msg.text.isNotBlank()) {
                contents.add(
                    mapOf(
                        "role" to if (msg.isUser) "user" else "model",
                        "parts" to listOf(mapOf("text" to msg.text))
                    )
                )
            }
        }
        contents.add(mapOf("role" to "user", "parts" to listOf(mapOf("text" to prompt))))
        return mapOf(
            "systemInstruction" to mapOf("parts" to listOf(mapOf("text" to systemText))),
            "contents" to contents,
            "generationConfig" to mapOf("temperature" to 0.7, "maxOutputTokens" to 2048)
        )
    }

    private fun encodeBitmapAsJpegBase64(bitmap: Bitmap): String {
        val maxDim = 1280
        val scale = min(maxDim.toFloat() / bitmap.width.coerceAtLeast(1), maxDim.toFloat() / bitmap.height.coerceAtLeast(1))
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        private const val PLACEHOLDER_KEY = "MY_GEMINI_API_KEY"

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(65, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        fun inferProviderFromKey(key: String): AiProvider? = ProviderProtocol.inferProviderFromKey(key)

        fun sanitizeModelId(raw: String): String = when (raw.trim()) {
            "", "gemini-3.8-flash", "gemini-live-native-audio" -> "gemini-2.5-flash"
            "gemini-3.5-flash-lite" -> "gemini-2.5-flash-lite"
            "gemini-4-argon" -> "gemini-2.5-pro"
            else -> raw.trim()
        }

        fun extractCandidateText(jsonString: String): String {
            return try {
                val root = ProviderProtocol.parseJson(jsonString) ?: return ""
                val candidates = root["candidates"] as? List<*> ?: return ""
                val firstCandidate = candidates.firstOrNull() as? Map<*, *> ?: return ""
                val content = firstCandidate["content"] as? Map<*, *> ?: return ""
                val parts = content["parts"] as? List<*> ?: return ""
                buildString {
                    for (part in parts) {
                        val partMap = part as? Map<*, *> ?: continue
                        val t = partMap["text"] as? String
                        if (!t.isNullOrEmpty()) append(t)
                    }
                }
            } catch (_: Exception) {
                ""
            }
        }

        fun extractActionTags(response: String): Pair<String, List<Pair<String, String>>> {
            val regex = Regex("""\[ACTION:([A-Z_]+)\|([^\]]*)]""")
            val actions = regex.findAll(response).map { m ->
                m.groupValues[1].trim() to m.groupValues[2].trim()
            }.toList()
            val cleanText = response.replace(regex, "").trim()
            return cleanText to actions
        }

        fun formatHttpError(code: Int, rawBody: String, provider: AiProvider = AiProvider.GEMINI): String {
            val errObj = ProviderProtocol.parseJson(rawBody)?.get("error") as? Map<*, *>
            val apiMsg = errObj?.get("message")?.toString().orEmpty()
            val name = provider.displayName
            return when (code) {
                400 -> "Bad $name request (400): ${apiMsg.ifBlank { "Check model ID or input format." }}"
                401, 403 -> "Invalid or unauthorized $name API key ($code). Check your key in Settings."
                404 -> "$name model not found (404). ${apiMsg.ifBlank { "Choose ${provider.defaultModel} in Settings." }}"
                429 -> "$name rate limit or quota exceeded (429). Retry shortly or switch provider."
                in 500..599 -> "$name server temporarily unavailable ($code)."
                else -> "$name API error ($code): ${apiMsg.ifBlank { rawBody.take(180) }}"
            }
        }

        fun mapNetworkException(e: Exception): Exception {
            return when (e) {
                is UnknownHostException -> IOException(
                    "No internet connection. Device & app control commands still execute locally."
                )
                is SocketTimeoutException -> IOException(
                    "AI API request timed out. Check internet connection and retry."
                )
                else -> e
            }
        }
    }
}
