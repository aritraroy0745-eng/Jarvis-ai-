package com.example.ai

import android.graphics.Bitmap
import com.example.model.AiMemoryItem
import com.example.model.AiProvider
import com.example.model.ChatMessage
import com.example.model.JarvisSettings
import kotlinx.coroutines.flow.Flow

data class AiStreamChunk(
    val accumulatedText: String,
    val isFinal: Boolean,
    val isPreviewMode: Boolean = false
)

data class GeneratedWebsiteBundle(
    val projectName: String,
    val html: String,
    val css: String,
    val js: String,
    val summary: String,
    val isPreviewMode: Boolean
)

data class ConnectionCheckResult(
    val connected: Boolean,
    val statusLabel: String,
    val details: String
)

interface AiRepository {
    fun hasActiveApiKey(): Boolean
    fun hasActiveKeyFor(settings: JarvisSettings): Boolean = hasActiveApiKey()

    fun generateChatResponseStream(
        prompt: String,
        settings: JarvisSettings,
        memories: List<AiMemoryItem>,
        recentHistory: List<ChatMessage> = emptyList(),
        actionSystemHint: String = ""
    ): Flow<AiStreamChunk>

    suspend fun analyzeImage(
        bitmap: Bitmap?,
        prompt: String,
        settings: JarvisSettings
    ): Result<String>

    suspend fun analyzeAudio(
        wavBytes: ByteArray,
        prompt: String,
        settings: JarvisSettings
    ): Result<String>

    suspend fun verifyWakePhraseAudio(
        wavBytes: ByteArray,
        preferredProvider: AiProvider = AiProvider.GEMINI
    ): Boolean?

    suspend fun generateWebsite(
        siteType: String,
        requirements: String,
        settings: JarvisSettings,
        openRouterApiKey: String
    ): Result<GeneratedWebsiteBundle>

    suspend fun assistWithCode(
        codeOrPrompt: String,
        mode: String, // "EXPLAIN" or "GENERATE"
        settings: JarvisSettings
    ): Result<String>

    suspend fun testConnection(settings: JarvisSettings): ConnectionCheckResult
}
