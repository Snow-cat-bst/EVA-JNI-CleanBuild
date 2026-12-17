package com.eva.companion

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class EvaConversation(
    val id: Long,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long
)

data class EvaMessage(
    val id: Long,
    val conversationId: Long,
    val role: String,
    val content: String,
    val createdAt: Long
)

data class EvaLongTermMemory(
    val id: Long,
    val category: String,
    val content: String,
    val source: String,
    val createdAt: Long,
    val updatedAt: Long,
    val pinned: Boolean
)

class EvaMemoryDatabase(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "eva_memory.db"
        private const val DATABASE_VERSION = 1

        private const val TABLE_CONVERSATIONS = "conversations"
        private const val TABLE_MESSAGES = "messages"
        private const val TABLE_MEMORIES = "long_term_memories"
        private const val TABLE_METADATA = "memory_metadata"
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE $TABLE_CONVERSATIONS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE $TABLE_MESSAGES (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                conversation_id INTEGER NOT NULL,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                FOREIGN KEY(conversation_id)
                    REFERENCES $TABLE_CONVERSATIONS(id)
                    ON DELETE CASCADE
            )
        """.trimIndent())

        db.execSQL("""
            CREATE INDEX idx_messages_conversation
            ON $TABLE_MESSAGES(conversation_id, created_at)
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE $TABLE_MEMORIES (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                category TEXT NOT NULL,
                content TEXT NOT NULL,
                source TEXT NOT NULL DEFAULT 'manual',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                pinned INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent())

        db.execSQL("""
            CREATE INDEX idx_memories_category
            ON $TABLE_MEMORIES(category)
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE $TABLE_METADATA (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
        """.trimIndent())
    }

    override fun onUpgrade(
        db: SQLiteDatabase,
        oldVersion: Int,
        newVersion: Int
    ) {
        // Future database migrations will be added here.
        // Never delete existing user memories during an upgrade.
    }

    fun createConversation(title: String = ""): Long {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("title", title)
            put("created_at", now)
            put("updated_at", now)
        }
        return writableDatabase.insertOrThrow(
            TABLE_CONVERSATIONS, null, values
        )
    }

    fun addMessage(
        conversationId: Long,
        role: String,
        content: String
    ): Long {
        require(role == "user" || role == "assistant") {
            "Only user and assistant messages can be saved."
        }
        require(content.isNotBlank()) {
            "Message content cannot be empty."
        }

        val now = System.currentTimeMillis()
        val db = writableDatabase

        val id = db.insertOrThrow(
            TABLE_MESSAGES,
            null,
            ContentValues().apply {
                put("conversation_id", conversationId)
                put("role", role)
                put("content", content)
                put("created_at", now)
            }
        )

        db.update(
            TABLE_CONVERSATIONS,
            ContentValues().apply {
                put("updated_at", now)
            },
            "id = ?",
            arrayOf(conversationId.toString())
        )

        return id
    }

    fun addExchange(
        conversationId: Long,
        userContent: String,
        assistantContent: String
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            addMessage(conversationId, "user", userContent)
            addMessage(conversationId, "assistant", assistantContent)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getMessages(conversationId: Long): List<EvaMessage> {
        val result = mutableListOf<EvaMessage>()

        readableDatabase.query(
            TABLE_MESSAGES,
            null,
            "conversation_id = ?",
            arrayOf(conversationId.toString()),
            null,
            null,
            "created_at ASC, id ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    EvaMessage(
                        id = cursor.getLong(
                            cursor.getColumnIndexOrThrow("id")
                        ),
                        conversationId = cursor.getLong(
                            cursor.getColumnIndexOrThrow("conversation_id")
                        ),
                        role = cursor.getString(
                            cursor.getColumnIndexOrThrow("role")
                        ),
                        content = cursor.getString(
                            cursor.getColumnIndexOrThrow("content")
                        ),
                        createdAt = cursor.getLong(
                            cursor.getColumnIndexOrThrow("created_at")
                        )
                    )
                )
            }
        }

        return result
    }

    fun getConversations(): List<EvaConversation> {
        val result = mutableListOf<EvaConversation>()

        readableDatabase.query(
            TABLE_CONVERSATIONS,
            null,
            null,
            null,
            null,
            null,
            "updated_at DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    EvaConversation(
                        id = cursor.getLong(
                            cursor.getColumnIndexOrThrow("id")
                        ),
                        title = cursor.getString(
                            cursor.getColumnIndexOrThrow("title")
                        ),
                        createdAt = cursor.getLong(
                            cursor.getColumnIndexOrThrow("created_at")
                        ),
                        updatedAt = cursor.getLong(
                            cursor.getColumnIndexOrThrow("updated_at")
                        )
                    )
                )
            }
        }

        return result
    }

    fun deleteConversation(conversationId: Long): Int {
        return writableDatabase.delete(
            TABLE_CONVERSATIONS,
            "id = ?",
            arrayOf(conversationId.toString())
        )
    }

    fun saveLongTermMemory(
        category: String,
        content: String,
        source: String = "manual",
        pinned: Boolean = false
    ): Long {
        require(category.isNotBlank())
        require(content.isNotBlank())

        val now = System.currentTimeMillis()

        return writableDatabase.insertOrThrow(
            TABLE_MEMORIES,
            null,
            ContentValues().apply {
                put("category", category)
                put("content", content)
                put("source", source)
                put("created_at", now)
                put("updated_at", now)
                put("pinned", if (pinned) 1 else 0)
            }
        )
    }

    fun getLongTermMemories(): List<EvaLongTermMemory> {
        val result = mutableListOf<EvaLongTermMemory>()

        readableDatabase.query(
            TABLE_MEMORIES,
            null,
            null,
            null,
            null,
            null,
            "pinned DESC, updated_at DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    EvaLongTermMemory(
                        id = cursor.getLong(
                            cursor.getColumnIndexOrThrow("id")
                        ),
                        category = cursor.getString(
                            cursor.getColumnIndexOrThrow("category")
                        ),
                        content = cursor.getString(
                            cursor.getColumnIndexOrThrow("content")
                        ),
                        source = cursor.getString(
                            cursor.getColumnIndexOrThrow("source")
                        ),
                        createdAt = cursor.getLong(
                            cursor.getColumnIndexOrThrow("created_at")
                        ),
                        updatedAt = cursor.getLong(
                            cursor.getColumnIndexOrThrow("updated_at")
                        ),
                        pinned = cursor.getInt(
                            cursor.getColumnIndexOrThrow("pinned")
                        ) == 1
                    )
                )
            }
        }

        return result
    }

    fun deleteLongTermMemory(memoryId: Long): Int {
        return writableDatabase.delete(
            TABLE_MEMORIES,
            "id = ?",
            arrayOf(memoryId.toString())
        )
    }

    fun putMetadata(key: String, value: String) {
        val now = System.currentTimeMillis()

        writableDatabase.insertWithOnConflict(
            TABLE_METADATA,
            null,
            ContentValues().apply {
                put("key", key)
                put("value", value)
                put("updated_at", now)
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getMetadata(key: String): String? {
        readableDatabase.query(
            TABLE_METADATA,
            arrayOf("value"),
            "key = ?",
            arrayOf(key),
            null,
            null,
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) {
                cursor.getString(0)
            } else {
                null
            }
        }
    }
}
