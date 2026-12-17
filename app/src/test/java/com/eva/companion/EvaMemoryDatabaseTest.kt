package com.eva.companion

import android.database.sqlite.SQLiteConstraintException
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EvaMemoryDatabaseTest {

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
    fun conversationAndMessagesCanBeSavedAndRead() {
        val conversationId =
            database.createConversation("Test conversation")

        val userId = database.addMessage(
            conversationId, "user", "Hello E-VA"
        )
        val assistantId = database.addMessage(
            conversationId, "assistant", "Hello!"
        )

        val messages = database.getMessages(conversationId)

        assertEquals(2, messages.size)
        assertEquals(userId, messages[0].id)
        assertEquals("user", messages[0].role)
        assertEquals("Hello E-VA", messages[0].content)
        assertEquals(assistantId, messages[1].id)
        assertEquals("assistant", messages[1].role)
        assertEquals("Hello!", messages[1].content)

        assertEquals(
            "Test conversation",
            database.getConversations().first().title
        )
    }

    @Test
    fun dataSurvivesDatabaseCloseAndReopen() {
        val conversationId =
            database.createConversation("Persistent conversation")

        database.addMessage(
            conversationId, "user", "This must survive restart."
        )

        database.saveLongTermMemory(
            "preference", "Keep chat history permanently."
        )

        database.putMetadata("test_key", "persistent_value")

        database.close()
        database = EvaMemoryDatabase(context)

        assertEquals(
            "This must survive restart.",
            database.getMessages(conversationId).single().content
        )

        assertEquals(
            "Keep chat history permanently.",
            database.getLongTermMemories().single().content
        )

        assertEquals(
            "persistent_value",
            database.getMetadata("test_key")
        )
    }

    @Test
    fun pinnedMemoriesAppearBeforeUnpinnedMemories() {
        database.saveLongTermMemory(
            "general", "Normal memory", pinned = false
        )
        database.saveLongTermMemory(
            "important", "Pinned memory", pinned = true
        )

        val memories = database.getLongTermMemories()

        assertEquals(2, memories.size)
        assertEquals("Pinned memory", memories[0].content)
        assertTrue(memories[0].pinned)
        assertEquals("Normal memory", memories[1].content)
        assertFalse(memories[1].pinned)
    }

    @Test
    fun metadataCanBeUpdated() {
        database.putMetadata("active_conversation", "100")
        database.putMetadata("active_conversation", "200")

        assertEquals(
            "200",
            database.getMetadata("active_conversation")
        )
        assertNull(database.getMetadata("missing_key"))
    }

    @Test
    fun deletingConversationCascadesMessagesButKeepsMemories() {
        val conversationId = database.createConversation("Delete me")

        database.addMessage(
            conversationId, "user", "Temporary message"
        )

        database.saveLongTermMemory(
            "important", "This memory must remain."
        )

        assertEquals(1, database.deleteConversation(conversationId))
        assertTrue(database.getMessages(conversationId).isEmpty())
        assertTrue(database.getConversations().isEmpty())

        assertEquals(
            "This memory must remain.",
            database.getLongTermMemories().single().content
        )
    }

    @Test
    fun invalidMessagesAreRejected() {
        val conversationId = database.createConversation()

        try {
            database.addMessage(conversationId, "system", "Invalid role")
            fail("Invalid role should be rejected.")
        } catch (_: IllegalArgumentException) {
        }

        try {
            database.addMessage(conversationId, "user", "   ")
            fail("Blank message should be rejected.")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test
    fun addExchangeSurvivesDatabaseCloseAndReopen() {
        val conversationId =
            database.createConversation("Exchange persistence test")

        database.addExchange(
            conversationId,
            "永久記憶測試 EVA-MEM-001",
            "E-VA 已收到並保存測試內容。"
        )

        database.close()
        database = EvaMemoryDatabase(context)

        val messages = database.getMessages(conversationId)

        assertEquals(2, messages.size)
        assertEquals("user", messages[0].role)
        assertEquals("永久記憶測試 EVA-MEM-001", messages[0].content)
        assertEquals("assistant", messages[1].role)
        assertEquals("E-VA 已收到並保存測試內容。", messages[1].content)
    }

    @Test
    fun activeConversationIdSurvivesDatabaseCloseAndReopen() {
        val conversationId =
            database.createConversation("Active conversation test")

        database.addExchange(
            conversationId,
            "測試對話 ID",
            "ID 保存測試成功。"
        )
        database.putMetadata(
            "active_conversation_id",
            conversationId.toString()
        )

        database.close()
        database = EvaMemoryDatabase(context)

        val restoredId = database
            .getMetadata("active_conversation_id")
            ?.toLongOrNull()

        assertEquals(conversationId, restoredId)

        val restoredConversation = database.getConversations()
            .firstOrNull { it.id == restoredId }

        assertNotNull(restoredConversation)
        assertEquals(2, database.getMessages(restoredId!!).size)
    }

    @Test
    fun messageCannotReferenceMissingConversation() {
        try {
            database.addMessage(
                999999L, "user", "Orphan message"
            )
            fail("Foreign key should reject missing conversation.")
        } catch (_: SQLiteConstraintException) {
        }
    }
}
