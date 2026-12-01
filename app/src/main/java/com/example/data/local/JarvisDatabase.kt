package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

data class ChatMessageEntity(
    val id: Long = 0L,
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isPreviewAi: Boolean = false,
    val actionNote: String? = null
)

data class AiMemoryEntity(
    val id: Long = 0L,
    val title: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class ReminderEntity(
    val id: Long = 0L,
    val title: String,
    val triggerAtMillis: Long,
    val isCompleted: Boolean = false
)

data class NoteEntity(
    val id: Long = 0L,
    val title: String,
    val body: String,
    val updatedAt: Long = System.currentTimeMillis()
)

data class WebsiteProjectEntity(
    val id: Long = 0L,
    val name: String,
    val siteType: String,
    val prompt: String,
    val htmlCode: String,
    val cssCode: String,
    val jsCode: String,
    val updatedAt: Long = System.currentTimeMillis()
)

data class CustomCommandEntity(
    val id: Long = 0L,
    val triggerPhrase: String,
    val actionType: String,
    val actionPayload: String
)

data class NotificationLogEntity(
    val id: Long = 0L,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val receivedAt: Long = System.currentTimeMillis()
)

interface ChatDao {
    fun observeMessages(): Flow<List<ChatMessageEntity>>
    suspend fun insert(entity: ChatMessageEntity): Long
    suspend fun clearAll()
}

interface MemoryDao {
    fun observeMemories(): Flow<List<AiMemoryEntity>>
    suspend fun getRecentMemories(): List<AiMemoryEntity>
    suspend fun insert(entity: AiMemoryEntity): Long
    suspend fun deleteById(id: Long)
    suspend fun clearAll()
}

interface ReminderDao {
    fun observeReminders(): Flow<List<ReminderEntity>>
    suspend fun insert(entity: ReminderEntity): Long
    suspend fun setCompleted(id: Long, completed: Boolean)
    suspend fun deleteById(id: Long)
}

interface NoteDao {
    fun observeNotes(): Flow<List<NoteEntity>>
    suspend fun insert(entity: NoteEntity): Long
    suspend fun deleteById(id: Long)
}

interface WebsiteProjectDao {
    fun observeProjects(): Flow<List<WebsiteProjectEntity>>
    suspend fun insert(entity: WebsiteProjectEntity): Long
    suspend fun deleteById(id: Long)
}

interface CustomCommandDao {
    fun observeCommands(): Flow<List<CustomCommandEntity>>
    suspend fun getAllOnce(): List<CustomCommandEntity>
    suspend fun insert(entity: CustomCommandEntity): Long
    suspend fun deleteById(id: Long)
}

interface NotificationLogDao {
    fun observeLogs(): Flow<List<NotificationLogEntity>>
    suspend fun insert(entity: NotificationLogEntity): Long
    suspend fun clearAll()
}

private class JarvisSqliteOpenHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS chat_messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                isUser INTEGER NOT NULL,
                text TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                isPreviewAi INTEGER NOT NULL,
                actionNote TEXT
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ai_memories (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                title TEXT NOT NULL,
                content TEXT NOT NULL,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS reminders (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                title TEXT NOT NULL,
                triggerAtMillis INTEGER NOT NULL,
                isCompleted INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS notes (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                title TEXT NOT NULL,
                body TEXT NOT NULL,
                updatedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS website_projects (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                siteType TEXT NOT NULL,
                prompt TEXT NOT NULL,
                htmlCode TEXT NOT NULL,
                cssCode TEXT NOT NULL,
                jsCode TEXT NOT NULL,
                updatedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS custom_commands (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                triggerPhrase TEXT NOT NULL,
                actionType TEXT NOT NULL,
                actionPayload TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS notification_logs (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                packageName TEXT NOT NULL,
                appLabel TEXT NOT NULL,
                title TEXT NOT NULL,
                text TEXT NOT NULL,
                receivedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    companion object {
        private const val DATABASE_NAME = "jarvis_ai_local.db"
        private const val DATABASE_VERSION = 1
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class JarvisDatabase private constructor(context: Context) {

    private val helper = JarvisSqliteOpenHelper(context)
    private val writeLock = Any()

    private val chatVersion = MutableStateFlow(0L)
    private val memoryVersion = MutableStateFlow(0L)
    private val reminderVersion = MutableStateFlow(0L)
    private val noteVersion = MutableStateFlow(0L)
    private val websiteVersion = MutableStateFlow(0L)
    private val customCommandVersion = MutableStateFlow(0L)
    private val notificationLogVersion = MutableStateFlow(0L)

    private val chatDaoImpl = object : ChatDao {
        override fun observeMessages(): Flow<List<ChatMessageEntity>> =
            chatVersion.mapLatest { queryMessages() }

        override suspend fun insert(entity: ChatMessageEntity): Long = withContext(Dispatchers.IO) {
            val rowId = synchronized(writeLock) {
                val values = ContentValues().apply {
                    if (entity.id > 0L) put("id", entity.id)
                    put("isUser", if (entity.isUser) 1 else 0)
                    put("text", entity.text)
                    put("timestamp", entity.timestamp)
                    put("isPreviewAi", if (entity.isPreviewAi) 1 else 0)
                    if (entity.actionNote != null) put("actionNote", entity.actionNote) else putNull("actionNote")
                }
                helper.writableDatabase.insertWithOnConflict("chat_messages", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            chatVersion.update { it + 1L }
            rowId
        }

        override suspend fun clearAll() {
            withContext(Dispatchers.IO) {
                synchronized(writeLock) {
                    helper.writableDatabase.delete("chat_messages", null, null)
                }
                chatVersion.update { it + 1L }
            }
        }

        private suspend fun queryMessages(): List<ChatMessageEntity> = withContext(Dispatchers.IO) {
            helper.readableDatabase.rawQuery(
                "SELECT id, isUser, text, timestamp, isPreviewAi, actionNote FROM chat_messages ORDER BY timestamp ASC",
                null
            ).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            ChatMessageEntity(
                                id = c.getLong(0),
                                isUser = c.getInt(1) != 0,
                                text = c.getString(2),
                                timestamp = c.getLong(3),
                                isPreviewAi = c.getInt(4) != 0,
                                actionNote = c.getNullableString(5)
                            )
                        )
                    }
                }
            }
        }
    }

    private val memoryDaoImpl = object : MemoryDao {
        override fun observeMemories(): Flow<List<AiMemoryEntity>> =
            memoryVersion.mapLatest { queryMemories(limit = null) }

        override suspend fun getRecentMemories(): List<AiMemoryEntity> = queryMemories(limit = 12)

        override suspend fun insert(entity: AiMemoryEntity): Long = withContext(Dispatchers.IO) {
            val rowId = synchronized(writeLock) {
                val values = ContentValues().apply {
                    if (entity.id > 0L) put("id", entity.id)
                    put("title", entity.title)
                    put("content", entity.content)
                    put("createdAt", entity.createdAt)
                }
                helper.writableDatabase.insertWithOnConflict("ai_memories", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            memoryVersion.update { it + 1L }
            rowId
        }

        override suspend fun deleteById(id: Long) {
            withContext(Dispatchers.IO) {
                synchronized(writeLock) {
                    helper.writableDatabase.delete("ai_memories", "id = ?", arrayOf(id.toString()))
                }
                memoryVersion.update { it + 1L }
            }
        }

        override suspend fun clearAll() {
            withContext(Dispatchers.IO) {
                synchronized(writeLock) {
                    helper.writableDatabase.delete("ai_memories", null, null)
                }
                memoryVersion.update { it + 1L }
            }
        }

        private suspend fun queryMemories(limit: Int?): List<AiMemoryEntity> = withContext(Dispatchers.IO) {
            val sql = if (limit != null) {
                "SELECT id, title, content, createdAt FROM ai_memories ORDER BY createdAt DESC LIMIT ?"
            } else {
                "SELECT id, title, content, createdAt FROM ai_memories ORDER BY createdAt DESC"
            }
            val args = if (limit != null) arrayOf(limit.toString()) else null
            helper.readableDatabase.rawQuery(sql, args).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            AiMemoryEntity(
                                id = c.getLong(0),
                                title = c.getString(1),
                                content = c.getString(2),
                                createdAt = c.getLong(3)
                            )
                        )
                    }
                }
            }
        }
    }

    private val reminderDaoImpl = object : ReminderDao {
        override fun observeReminders(): Flow<List<ReminderEntity>> =
            reminderVersion.mapLatest { queryReminders() }

        override suspend fun insert(entity: ReminderEntity): Long = withContext(Dispatchers.IO) {
            val rowId = synchronized(writeLock) {
                val values = ContentValues().apply {
                    if (entity.id > 0L) put("id", entity.id)
                    put("title", entity.title)
                    put("triggerAtMillis", entity.triggerAtMillis)
                    put("isCompleted", if (entity.isCompleted) 1 else 0)
                }
                helper.writableDatabase.insertWithOnConflict("reminders", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            reminderVersion.update { it + 1L }
            rowId
        }

        override suspend fun setCompleted(id: Long, completed: Boolean) {
            withContext(Dispatchers.IO) {
                synchronized(writeLock) {
                    val values = ContentValues().apply {
                        put("isCompleted", if (completed) 1 else 0)
                    }
                    helper.writableDatabase.update("reminders", values, "id = ?", arrayOf(id.toString()))
                }
                reminderVersion.update { it + 1L }
            }
        }

        override suspend fun deleteById(id: Long) {
            withContext(Dispatchers.IO) {
                synchronized(writeLock) {
                    helper.writableDatabase.delete("reminders", "id = ?", arrayOf(id.toString()))
                }
                reminderVersion.update { it + 1L }
            }
        }

        private suspend fun queryReminders(): List<ReminderEntity> = withContext(Dispatchers.IO) {
            helper.readableDatabase.rawQuery(
                "SELECT id, title, triggerAtMillis, isCompleted FROM reminders ORDER BY triggerAtMillis ASC",
                null
            ).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            ReminderEntity(
                                id = c.getLong(0),
                                title = c.getString(1),
                                triggerAtMillis = c.getLong(2),
                                isCompleted = c.getInt(3) != 0
                            )
                        )
                    }
                }
            }
        }
    }

    private val noteDaoImpl = object : NoteDao {
        override fun observeNotes(): Flow<List<NoteEntity>> =
            noteVersion.mapLatest { queryNotes() }

        override suspend fun insert(entity: NoteEntity): Long = withContext(Dispatchers.IO) {
            val rowId = synchronized(writeLock) {
                val values = ContentValues().apply {
                    if (entity.id > 0L) put("id", entity.id)
                    put("title", entity.title)
                    put("body", entity.body)
                    put("updatedAt", entity.updatedAt)
                }
                helper.writableDatabase.insertWithOnConflict("notes", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            noteVersion.update { it + 1L }
            rowId
        }

        override suspend fun deleteById(id: Long) {
            withContext(Dispatchers.IO) {
                synchronized(writeLock) {
                    helper.writableDatabase.delete("notes", "id = ?", arrayOf(id.toString()))
                }
                noteVersion.update { it + 1L }
            }
        }

        private suspend fun queryNotes(): List<NoteEntity> = withContext(Dispatchers.IO) {
            helper.readableDatabase.rawQuery(
                "SELECT id, title, body, updatedAt FROM notes ORDER BY updatedAt DESC",
                null
            ).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            NoteEntity(
                                id = c.getLong(0),
                                title = c.getString(1),
                                body = c.getString(2),
                                updatedAt = c.getLong(3)
                            )
                        )
                    }
                }
            }
        }
    }

    private val websiteProjectDaoImpl = object : WebsiteProjectDao {
        override fun observeProjects(): Flow<List<WebsiteProjectEntity>> =
            websiteVersion.mapLatest { queryProjects() }

        override suspend fun insert(entity: WebsiteProjectEntity): Long = withContext(Dispatchers.IO) {
            val rowId = synchronized(writeLock) {
                val values = ContentValues().apply {
                    if (entity.id > 0L) put("id", entity.id)
                    put("name", entity.name)
                    put("siteType", entity.siteType)
                    put("prompt", entity.prompt)
                    put("htmlCode", entity.htmlCode)
                    put("cssCode", entity.cssCode)
                    put("jsCode", entity.jsCode)
                    put("updatedAt", entity.updatedAt)
                }
                helper.writableDatabase.insertWithOnConflict("website_projects", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            websiteVersion.update { it + 1L }
            rowId
        }

        override suspend fun deleteById(id: Long) {
            withContext(Dispatchers.IO) {
                synchronized(writeLock) {
                    helper.writableDatabase.delete("website_projects", "id = ?", arrayOf(id.toString()))
                }
                websiteVersion.update { it + 1L }
            }
        }

        private suspend fun queryProjects(): List<WebsiteProjectEntity> = withContext(Dispatchers.IO) {
            helper.readableDatabase.rawQuery(
                "SELECT id, name, siteType, prompt, htmlCode, cssCode, jsCode, updatedAt FROM website_projects ORDER BY updatedAt DESC",
                null
            ).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            WebsiteProjectEntity(
                                id = c.getLong(0),
                                name = c.getString(1),
                                siteType = c.getString(2),
                                prompt = c.getString(3),
                                htmlCode = c.getString(4),
                                cssCode = c.getString(5),
                                jsCode = c.getString(6),
                                updatedAt = c.getLong(7)
                            )
                        )
                    }
                }
            }
        }
    }

    private val customCommandDaoImpl = object : CustomCommandDao {
        override fun observeCommands(): Flow<List<CustomCommandEntity>> =
            customCommandVersion.mapLatest { queryCommands(orderByIdDesc = true) }

        override suspend fun getAllOnce(): List<CustomCommandEntity> =
            queryCommands(orderByIdDesc = false)

        override suspend fun insert(entity: CustomCommandEntity): Long = withContext(Dispatchers.IO) {
            val rowId = synchronized(writeLock) {
                val values = ContentValues().apply {
                    if (entity.id > 0L) put("id", entity.id)
                    put("triggerPhrase", entity.triggerPhrase)
                    put("actionType", entity.actionType)
                    put("actionPayload", entity.actionPayload)
                }
                helper.writableDatabase.insertWithOnConflict("custom_commands", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            customCommandVersion.update { it + 1L }
            rowId
        }

        override suspend fun deleteById(id: Long) {
            withContext(Dispatchers.IO) {
                synchronized(writeLock) {
                    helper.writableDatabase.delete("custom_commands", "id = ?", arrayOf(id.toString()))
                }
                customCommandVersion.update { it + 1L }
            }
        }

        private suspend fun queryCommands(orderByIdDesc: Boolean): List<CustomCommandEntity> =
            withContext(Dispatchers.IO) {
                val orderClause = if (orderByIdDesc) " ORDER BY id DESC" else ""
                helper.readableDatabase.rawQuery(
                    "SELECT id, triggerPhrase, actionType, actionPayload FROM custom_commands$orderClause",
                    null
                ).use { c ->
                    buildList {
                        while (c.moveToNext()) {
                            add(
                                CustomCommandEntity(
                                    id = c.getLong(0),
                                    triggerPhrase = c.getString(1),
                                    actionType = c.getString(2),
                                    actionPayload = c.getString(3)
                                )
                            )
                        }
                    }
                }
            }
    }

    private val notificationLogDaoImpl = object : NotificationLogDao {
        override fun observeLogs(): Flow<List<NotificationLogEntity>> =
            notificationLogVersion.mapLatest { queryLogs() }

        override suspend fun insert(entity: NotificationLogEntity): Long = withContext(Dispatchers.IO) {
            val rowId = synchronized(writeLock) {
                val values = ContentValues().apply {
                    if (entity.id > 0L) put("id", entity.id)
                    put("packageName", entity.packageName)
                    put("appLabel", entity.appLabel)
                    put("title", entity.title)
                    put("text", entity.text)
                    put("receivedAt", entity.receivedAt)
                }
                helper.writableDatabase.insertWithOnConflict("notification_logs", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            notificationLogVersion.update { it + 1L }
            rowId
        }

        override suspend fun clearAll() {
            withContext(Dispatchers.IO) {
                synchronized(writeLock) {
                    helper.writableDatabase.delete("notification_logs", null, null)
                }
                notificationLogVersion.update { it + 1L }
            }
        }

        private suspend fun queryLogs(): List<NotificationLogEntity> = withContext(Dispatchers.IO) {
            helper.readableDatabase.rawQuery(
                "SELECT id, packageName, appLabel, title, text, receivedAt FROM notification_logs ORDER BY receivedAt DESC LIMIT 100",
                null
            ).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            NotificationLogEntity(
                                id = c.getLong(0),
                                packageName = c.getString(1),
                                appLabel = c.getString(2),
                                title = c.getString(3),
                                text = c.getString(4),
                                receivedAt = c.getLong(5)
                            )
                        )
                    }
                }
            }
        }
    }

    fun chatDao(): ChatDao = chatDaoImpl
    fun memoryDao(): MemoryDao = memoryDaoImpl
    fun reminderDao(): ReminderDao = reminderDaoImpl
    fun noteDao(): NoteDao = noteDaoImpl
    fun websiteProjectDao(): WebsiteProjectDao = websiteProjectDaoImpl
    fun customCommandDao(): CustomCommandDao = customCommandDaoImpl
    fun notificationLogDao(): NotificationLogDao = notificationLogDaoImpl

    companion object {
        @Volatile
        private var INSTANCE: JarvisDatabase? = null

        fun getInstance(context: Context): JarvisDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: JarvisDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}

private fun Cursor.getNullableString(columnIndex: Int): String? =
    if (isNull(columnIndex)) null else getString(columnIndex)
