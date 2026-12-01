package com.example.ai

import com.example.model.AiProvider
import com.example.model.AppLanguage
import com.example.model.ChatMessage
import com.example.model.JarvisSettings
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Pure HTTP & JSON helpers for Multi-Provider AI (Gemini, Groq, Claude, OpenAI, OpenRouter, Custom).
 */
internal object ProviderProtocol {

    val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    val WAV_MEDIA = "audio/wav".toMediaType()
    private val moshi: Moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    fun toJson(map: Map<String, Any?>): String = mapAdapter.toJson(map)

    fun parseJson(raw: String): Map<String, Any?>? = runCatching { mapAdapter.fromJson(raw) }.getOrNull()

    fun stripMarkdownFence(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```json")
            .removePrefix("```html")
            .removePrefix("```kotlin")
            .removePrefix("```python")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    fun inferProviderFromKey(key: String): AiProvider? {
        val k = key.trim()
        return when {
            k.startsWith("AIza") -> AiProvider.GEMINI
            k.startsWith("gsk_") -> AiProvider.GROQ
            k.startsWith("sk-ant-") -> AiProvider.CLAUDE
            k.startsWith("sk-or-") -> AiProvider.OPENROUTER
            k.startsWith("sk-") -> AiProvider.OPENAI
            else -> null
        }
    }

    fun resolveEndpoint(provider: AiProvider, settings: JarvisSettings): String = when (provider) {
        AiProvider.GEMINI -> GeminiApiRepository.DEFAULT_BASE_URL
        AiProvider.GROQ -> AiProvider.GROQ.defaultEndpoint
        AiProvider.CLAUDE -> AiProvider.CLAUDE.defaultEndpoint
        AiProvider.OPENAI -> AiProvider.OPENAI.defaultEndpoint
        AiProvider.OPENROUTER -> settings.openRouterEndpoint.trim().ifBlank { AiProvider.OPENROUTER.defaultEndpoint }
        AiProvider.CUSTOM -> settings.customAiEndpoint.trim().ifBlank { AiProvider.CUSTOM.defaultEndpoint }
    }

    fun resolveModel(provider: AiProvider, settings: JarvisSettings): String {
        val chosen = settings.selectedModelId.trim()
        return when (provider) {
            AiProvider.GEMINI -> GeminiApiRepository.sanitizeModelId(chosen)
            AiProvider.OPENROUTER -> chosen.ifBlank { settings.openRouterModel.ifBlank { provider.defaultModel } }
            AiProvider.CUSTOM -> settings.customAiModel.ifBlank { chosen.ifBlank { provider.defaultModel } }
            else -> chosen.ifBlank { provider.defaultModel }
        }
    }

    fun languageDirective(language: AppLanguage): String = when (language) {
        AppLanguage.HINDI -> "Respond primarily in natural Hindi (हिन्दी) unless the user uses another language."
        AppLanguage.BENGALI -> "Respond primarily in natural Bengali (বাংলা) unless the user uses another language."
        AppLanguage.ENGLISH -> "Respond in clear English."
        AppLanguage.AUTO -> "Detect the user's language (English, Hindi, or Bengali) and reply naturally in that same language."
    }

    fun buildOpenAiMessages(
        systemText: String,
        prompt: String,
        recentHistory: List<ChatMessage>,
        base64Image: String? = null
    ): List<Map<String, Any?>> {
        val msgs = mutableListOf<Map<String, Any?>>()
        msgs.add(mapOf("role" to "system", "content" to systemText))
        recentHistory.takeLast(8).forEach { msg ->
            if (msg.text.isNotBlank()) {
                msgs.add(
                    mapOf(
                        "role" to if (msg.isUser) "user" else "assistant",
                        "content" to msg.text
                    )
                )
            }
        }
        if (base64Image != null) {
            msgs.add(
                mapOf(
                    "role" to "user",
                    "content" to listOf(
                        mapOf("type" to "text", "text" to prompt),
                        mapOf(
                            "type" to "image_url",
                            "image_url" to mapOf("url" to "data:image/jpeg;base64,$base64Image")
                        )
                    )
                )
            )
        } else {
            msgs.add(mapOf("role" to "user", "content" to prompt))
        }
        return msgs
    }

    fun extractOpenAiContent(jsonString: String): String {
        val root = parseJson(jsonString) ?: return ""
        val choices = root["choices"] as? List<*> ?: return ""
        val first = choices.firstOrNull() as? Map<*, *> ?: return ""
        // Handle both standard chat completion message and SSE delta
        val delta = first["delta"] as? Map<*, *>
        if (delta != null) {
            return delta["content"]?.toString().orEmpty()
        }
        val msg = first["message"] as? Map<*, *>
        return msg?.get("content")?.toString().orEmpty()
    }

    fun extractClaudeContent(jsonString: String): String {
        val root = parseJson(jsonString) ?: return ""
        // Streaming content_block_delta
        val delta = root["delta"] as? Map<*, *>
        if (delta != null) {
            return delta["text"]?.toString().orEmpty()
        }
        // Standard response content array
        val content = root["content"] as? List<*> ?: return ""
        return buildString {
            for (item in content) {
                val m = item as? Map<*, *> ?: continue
                if (m["type"] == "text") {
                    append(m["text"]?.toString().orEmpty())
                }
            }
        }
    }

    fun executeOpenAiChat(
        client: OkHttpClient,
        endpoint: String,
        apiKey: String,
        model: String,
        messages: List<Map<String, Any?>>,
        provider: AiProvider,
        maxTokens: Int = 2048
    ): Result<String> {
        val payload = mapOf(
            "model" to model,
            "messages" to messages,
            "temperature" to 0.7,
            "max_tokens" to maxTokens
        )
        val reqBuilder = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
        if (provider == AiProvider.OPENROUTER) {
            reqBuilder.addHeader("HTTP-Referer", "https://jarvis-ai.local")
            reqBuilder.addHeader("X-Title", "JARVIS AI Android")
        }
        val request = reqBuilder.post(toJson(payload).toRequestBody(JSON_MEDIA)).build()
        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return Result.failure(IOException(GeminiApiRepository.formatHttpError(resp.code, raw, provider)))
            }
            val text = extractOpenAiContent(raw).trim()
            return if (text.isNotEmpty()) Result.success(text)
            else Result.failure(IOException("${provider.displayName} returned an empty response."))
        }
    }

    fun executeClaudeMessages(
        client: OkHttpClient,
        endpoint: String,
        apiKey: String,
        model: String,
        systemText: String,
        userContent: Any,
        recentHistory: List<ChatMessage> = emptyList(),
        maxTokens: Int = 2048
    ): Result<String> {
        val messages = mutableListOf<Map<String, Any?>>()
        recentHistory.takeLast(8).forEach { msg ->
            if (msg.text.isNotBlank()) {
                messages.add(
                    mapOf(
                        "role" to if (msg.isUser) "user" else "assistant",
                        "content" to msg.text
                    )
                )
            }
        }
        messages.add(mapOf("role" to "user", "content" to userContent))
        val payload = mapOf(
            "model" to model,
            "max_tokens" to maxTokens,
            "system" to systemText,
            "messages" to messages
        )
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(toJson(payload).toRequestBody(JSON_MEDIA))
            .build()
        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return Result.failure(IOException(GeminiApiRepository.formatHttpError(resp.code, raw, AiProvider.CLAUDE)))
            }
            val text = extractClaudeContent(raw).trim()
            return if (text.isNotEmpty()) Result.success(text)
            else Result.failure(IOException("Claude returned an empty response."))
        }
    }

    fun transcribeWhisperAudio(
        client: OkHttpClient,
        provider: AiProvider,
        apiKey: String,
        wavBytes: ByteArray
    ): String? {
        val (url, model) = when (provider) {
            AiProvider.GROQ -> "https://api.groq.com/openai/v1/audio/transcriptions" to "whisper-large-v3-turbo"
            AiProvider.OPENAI -> "https://api.openai.com/v1/audio/transcriptions" to "whisper-1"
            else -> return null
        }
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", "wake.wav", wavBytes.toRequestBody(WAV_MEDIA))
            .addFormDataPart("model", model)
            .build()
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(body)
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = resp.body?.string() ?: return@use null
                parseJson(json)?.get("text")?.toString()?.trim()
            }
        }.getOrNull()
    }
}
