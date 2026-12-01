package com.example.data.repository

import com.example.data.local.AiMemoryEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.CustomCommandEntity
import com.example.data.local.JarvisDatabase
import com.example.data.local.NoteEntity
import com.example.data.local.NotificationLogEntity
import com.example.data.local.ReminderEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.WebsiteProjectEntity
import com.example.model.AiMemoryItem
import com.example.model.ChatMessage
import com.example.model.CustomCommand
import com.example.model.JarvisSettings
import com.example.model.NoteItem
import com.example.model.NotificationLogItem
import com.example.model.ReminderItem
import com.example.model.WebsiteProject
import com.example.security.SecurityManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class JarvisRepository(
    private val db: JarvisDatabase,
    private val settingsStore: SettingsDataStore,
    private val securityManager: SecurityManager
) {
    val settings: Flow<JarvisSettings> = settingsStore.settingsFlow

    val chatMessages: Flow<List<ChatMessage>> = db.chatDao().observeMessages().map { list ->
        list.map {
            ChatMessage(
                id = it.id,
                isUser = it.isUser,
                text = it.text,
                timestamp = it.timestamp,
                isPreviewAi = it.isPreviewAi,
                actionNote = it.actionNote
            )
        }
    }

    val memories: Flow<List<AiMemoryItem>> = db.memoryDao().observeMemories().map { list ->
        list.map { AiMemoryItem(it.id, it.title, it.content, it.createdAt) }
    }

    val reminders: Flow<List<ReminderItem>> = db.reminderDao().observeReminders().map { list ->
        list.map { ReminderItem(it.id, it.title, it.triggerAtMillis, it.isCompleted) }
    }

    val notes: Flow<List<NoteItem>> = db.noteDao().observeNotes().map { list ->
        list.map { NoteItem(it.id, it.title, it.body, it.updatedAt) }
    }

    val websiteProjects: Flow<List<WebsiteProject>> = db.websiteProjectDao().observeProjects().map { list ->
        list.map {
            WebsiteProject(
                id = it.id,
                name = it.name,
                siteType = it.siteType,
                prompt = it.prompt,
                htmlCode = it.htmlCode,
                cssCode = it.cssCode,
                jsCode = it.jsCode,
                updatedAt = it.updatedAt
            )
        }
    }

    val customCommands: Flow<List<CustomCommand>> = db.customCommandDao().observeCommands().map { list ->
        list.map { CustomCommand(it.id, it.triggerPhrase, it.actionType, it.actionPayload) }
    }

    val notificationLogs: Flow<List<NotificationLogItem>> = db.notificationLogDao().observeLogs().map { list ->
        list.map {
            NotificationLogItem(
                id = it.id,
                packageName = it.packageName,
                appLabel = it.appLabel,
                title = it.title,
                text = it.text,
                receivedAt = it.receivedAt
            )
        }
    }

    suspend fun updateSettings(transform: (JarvisSettings) -> JarvisSettings) =
        settingsStore.update(transform)

    suspend fun addMessage(message: ChatMessage) {
        db.chatDao().insert(
            ChatMessageEntity(
                isUser = message.isUser,
                text = message.text,
                timestamp = message.timestamp,
                isPreviewAi = message.isPreviewAi,
                actionNote = message.actionNote
            )
        )
    }

    suspend fun clearChatHistory() = db.chatDao().clearAll()

    suspend fun addMemory(title: String, content: String) {
        db.memoryDao().insert(AiMemoryEntity(title = title.trim(), content = content.trim()))
    }

    suspend fun getRecentMemories(): List<AiMemoryItem> =
        db.memoryDao().getRecentMemories().map { AiMemoryItem(it.id, it.title, it.content, it.createdAt) }

    suspend fun deleteMemory(id: Long) = db.memoryDao().deleteById(id)
    suspend fun clearAllMemories() = db.memoryDao().clearAll()

    suspend fun addReminder(title: String, triggerAtMillis: Long): Long =
        db.reminderDao().insert(ReminderEntity(title = title.trim(), triggerAtMillis = triggerAtMillis))

    suspend fun setReminderCompleted(id: Long, completed: Boolean) =
        db.reminderDao().setCompleted(id, completed)

    suspend fun deleteReminder(id: Long) = db.reminderDao().deleteById(id)

    suspend fun saveNote(id: Long = 0L, title: String, body: String) {
        db.noteDao().insert(
            NoteEntity(
                id = id,
                title = title.trim().ifEmpty { "Untitled Note" },
                body = body.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteNote(id: Long) = db.noteDao().deleteById(id)

    suspend fun saveWebsiteProject(project: WebsiteProject): Long =
        db.websiteProjectDao().insert(
            WebsiteProjectEntity(
                id = project.id,
                name = project.name,
                siteType = project.siteType,
                prompt = project.prompt,
                htmlCode = project.htmlCode,
                cssCode = project.cssCode,
                jsCode = project.jsCode,
                updatedAt = System.currentTimeMillis()
            )
        )

    suspend fun deleteWebsiteProject(id: Long) = db.websiteProjectDao().deleteById(id)

    suspend fun addCustomCommand(trigger: String, actionType: String, payload: String) {
        db.customCommandDao().insert(
            CustomCommandEntity(
                triggerPhrase = trigger.trim().lowercase(),
                actionType = actionType,
                actionPayload = payload.trim()
            )
        )
    }

    suspend fun getCustomCommandsOnce(): List<CustomCommand> =
        db.customCommandDao().getAllOnce().map {
            CustomCommand(it.id, it.triggerPhrase, it.actionType, it.actionPayload)
        }

    suspend fun deleteCustomCommand(id: Long) = db.customCommandDao().deleteById(id)

    suspend fun clearNotificationLogs() = db.notificationLogDao().clearAll()

    fun saveApiConfigSecret(value: String): Boolean =
        securityManager.saveProviderKey(com.example.model.AiProvider.GEMINI, value)

    fun readApiConfigSecret(): String =
        securityManager.readProviderKey(com.example.model.AiProvider.GEMINI)

    fun hasApiConfigSecret(): Boolean =
        securityManager.hasProviderKey(com.example.model.AiProvider.GEMINI)

    fun saveProviderKey(provider: com.example.model.AiProvider, value: String): Boolean =
        securityManager.saveProviderKey(provider, value)

    fun readProviderKey(provider: com.example.model.AiProvider): String =
        securityManager.readProviderKey(provider)

    fun hasProviderKey(provider: com.example.model.AiProvider): Boolean =
        securityManager.hasProviderKey(provider)

    fun configuredProviders(): List<com.example.model.AiProvider> =
        securityManager.configuredProviders()

    fun saveOpenRouterKey(value: String): Boolean =
        securityManager.saveProviderKey(com.example.model.AiProvider.OPENROUTER, value)

    fun readOpenRouterKey(): String =
        securityManager.readProviderKey(com.example.model.AiProvider.OPENROUTER)

    fun clearAllEncryptedSecrets() = securityManager.clearAllSecrets()
}
