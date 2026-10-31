package com.sosapppro

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.chat.DirectChatService
import com.sosapppro.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class ReceivedSosRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    @get:Rule val migration = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SosDatabase::class.java)

    @Test fun migrationKeepsExistingRequestsAndChatsVisible() {
        val name = "hidden-migration-${UUID.randomUUID()}"
        try {
            migration.createDatabase(name, 6).use {
                it.execSQL("INSERT INTO messages VALUES('id','origin',1,'signed',0,1,0,1,1,999,7,0,0)")
                it.execSQL("INSERT INTO direct_rooms VALUES('peer','Friend',100)")
            }
            migration.runMigrationsAndValidate(name, 7, true, HIDDEN_SOS_MIGRATION).use { db ->
                db.query("SELECT payload FROM messages WHERE id NOT IN (SELECT messageId FROM hidden_sos)").use {
                    assertTrue(it.moveToFirst()); assertEquals("signed", it.getString(0))
                }
                db.query("SELECT name FROM direct_rooms").use { assertTrue(it.moveToFirst()); assertEquals("Friend", it.getString(0)) }
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun dismissalSurvivesReopenAndNewRevisionWhileQuickReplyQueuesForCorrectSenderOffline() = runBlocking {
        val name = "received-actions-${UUID.randomUUID()}"
        val signer = DirectTestSigner()
        var db = Room.databaseBuilder(context, SosDatabase::class.java, name).build()
        val remote = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        try {
            val repository = SosRepository(db, signer)
            val sender = SosRepository(remote, DirectTestSigner())
            repository.initialize(); sender.initialize()
            val id = sender.saveSos("ช่วยด้วย", null)
            repository.receive(sender.dao.message(id)!!.signed(), 7)
            val original = repository.dao.message(id)!!
            val chat = DirectChatService(db, signer)
            assertEquals(original.originNodeId, chat.sendSosHelp(original))
            val queued = chat.dao.pending(original.originNodeId).single()
            assertEquals("กำลังไปช่วยเหลือ", queued.text)
            assertTrue(queued.mine)
            assertNull(repository.dao.user()!!.cloudUid)
            val outbox = repository.dao.pending()
            repository.hideReceivedSos(id)
            assertTrue(repository.messages.first().isEmpty())
            assertEquals(original, repository.dao.message(id))
            assertEquals(outbox, repository.dao.pending())
            assertTrue(repository.dao.relayCandidates(System.currentTimeMillis(), "another-peer").any { it.id == id })
            val owned = repository.saveSos("ของฉัน", null)
            assertTrue(runCatching { repository.hideReceivedSos(owned) }.isFailure)
            sender.saveSos("พิกัดใหม่", null)
            repository.receive(sender.dao.message(id)!!.signed(), 7)
            assertFalse(repository.messages.first().any { it.id == id })
            sender.cancelSos(id)
            repository.receive(sender.dao.message(id)!!.signed(), 7)
            assertTrue(runCatching { chat.sendSosHelp(original) }.isFailure)
            assertEquals(1, chat.dao.pending(original.originNodeId).size)
            db.close()
            db = Room.databaseBuilder(context, SosDatabase::class.java, name).build()
            assertFalse(SosRepository(db, signer).messages.first().any { it.id == id })
            assertEquals("กำลังไปช่วยเหลือ", db.directDao().pending(original.originNodeId).single().text)
        } finally { db.close(); remote.close(); context.deleteDatabase(name) }
    }
}
