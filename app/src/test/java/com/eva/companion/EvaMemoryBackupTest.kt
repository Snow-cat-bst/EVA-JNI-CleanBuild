package com.eva.companion

import android.database.sqlite.SQLiteDatabase
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EvaMemoryBackupTest {

    private val context
        get() = RuntimeEnvironment.getApplication()

    private lateinit var database: EvaMemoryDatabase

    @Before
    fun setUp() {
        context.deleteDatabase("eva_memory.db")
        database = EvaMemoryDatabase(context)
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase("eva_memory.db")
    }

    @Test
    fun snapshotContainsAllMemoryTablesAndData() {
        val conversationId =
            database.createConversation("Backup test conversation")

        database.addExchange(
            conversationId,
            "Backup user message",
            "Backup assistant response"
        )

        database.saveLongTermMemory(
            "test",
            "Backup memory content",
            pinned = true
        )

        database.putMetadata(
            "active_conversation_id",
            conversationId.toString()
        )

        database.close()

        var snapshot: File? = null

        try {
            snapshot = EvaMemoryBackup.createSnapshot(context)

            assertTrue(snapshot.exists())
            assertTrue(snapshot.length() > 0L)

            SQLiteDatabase.openDatabase(
                snapshot.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            ).use { db ->

                val expectedTables = listOf(
                    "conversations",
                    "messages",
                    "long_term_memories",
                    "memory_metadata"
                )

                expectedTables.forEach { table ->
                    db.rawQuery(
                        "SELECT name FROM sqlite_master " +
                            "WHERE type = 'table' AND name = ?",
                        arrayOf(table)
                    ).use { cursor ->
                        assertTrue(
                            "Missing table: $table",
                            cursor.moveToFirst()
                        )
                    }
                }

                assertEquals(1L, countRows(db, "conversations"))
                assertEquals(2L, countRows(db, "messages"))
                assertEquals(1L, countRows(db, "long_term_memories"))
                assertEquals(1L, countRows(db, "memory_metadata"))

                db.rawQuery(
                    "PRAGMA integrity_check",
                    null
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("ok", cursor.getString(0))
                }

                db.rawQuery(
                    "PRAGMA foreign_key_check",
                    null
                ).use { cursor ->
                    assertFalse(cursor.moveToFirst())
                }
            }
        } finally {
            snapshot?.delete()
        }
    }

    private fun countRows(
        db: SQLiteDatabase,
        table: String
    ): Long {
        require(
            table in listOf(
                "conversations",
                "messages",
                "long_term_memories",
                "memory_metadata"
            )
        )

        db.rawQuery(
            "SELECT COUNT(*) FROM $table",
            null
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            return cursor.getLong(0)
        }
    }
}
