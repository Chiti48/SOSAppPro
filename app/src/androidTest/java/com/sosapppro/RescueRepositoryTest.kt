package com.sosapppro

import androidx.room.Room
import androidx.room.withTransaction
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.sosapppro.chat.DirectChatService
import com.sosapppro.data.*
import com.sosapppro.domain.SosBody
import com.sosapppro.domain.wireJson
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class RescueRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    @get:Rule val migration = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SosDatabase::class.java)
    private val helper = DirectTestSigner()
    private val author = DirectTestSigner()
    private val body = SosBody(id = UUID.randomUUID().toString(), originNodeId = author.nodeId,
        localUuid = UUID.randomUUID().toString(), authorName = "ผู้แจ้ง", text = "ช่วยด้วย", revision = 1,
        createdAt = 1, updatedAt = 1, expiresAt = 100, active = true)
    private val message = MessageEntity(body.id, author.nodeId, 1, wireJson.encodeToString(author.sign(body)), false, true, false, 1, 1, 100, 7)
    private fun rescue(db: SosDatabase, time: Long = 50) = RescueRepository(db, DirectChatService(db, helper)) { time }
    private suspend fun seed(db: SosDatabase) {
        db.dao().insertUser(UserEntity(localUuid = "user", nodeId = helper.nodeId, displayName = "Helper", rescuer = true, createdAt = 1, updatedAt = 1))
        db.dao().insertMessage(message)
    }

    @Test fun migrationPreservesSosAndQueues() {
        val name = "rescue-migration-${UUID.randomUUID()}"
        try {
            migration.createDatabase(name, 4).use {
                it.execSQL("INSERT INTO users VALUES(1,'uuid','node','Helper',NULL,1,0,1,0,1,1)")
                it.execSQL("INSERT INTO messages VALUES('id','origin',1,'signed',0,1,0,1,1,999,7,0,0)")
                it.execSQL("INSERT INTO outbox VALUES('USER:uuid','USER','uuid',1,'PENDING',0,NULL)")
                it.execSQL("INSERT INTO direct_rooms VALUES('peer','Friend',100)")
            }
            migration.runMigrationsAndValidate(name, 5, true, RESCUE_MIGRATION).use { db ->
                db.query("SELECT payload,active FROM messages").use { assertTrue(it.moveToFirst()); assertEquals("signed", it.getString(0)); assertEquals(1, it.getInt(1)) }
                db.query("SELECT COUNT(*) FROM outbox").use { assertTrue(it.moveToFirst()); assertEquals(1, it.getInt(0)) }
                db.query("SELECT name FROM direct_rooms").use { assertTrue(it.moveToFirst()); assertEquals("Friend", it.getString(0)) }
                db.query("SELECT COUNT(*) FROM rescue_cases").use { assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0)) }
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun lifecycleAndNotesSurviveReopenWithoutChangingSenderOrOutbox() = runBlocking {
        val name = "rescue-persistence-${UUID.randomUUID()}"
        var db = Room.databaseBuilder(context, SosDatabase::class.java, name).build()
        try {
            seed(db)
            val repo = rescue(db)
            repo.saveNote(message.id, "จุดนัดพบหน้าโรงเรียน")
            repo.setStage(message.id, RescueStage.ACCEPTED)
            repo.setStage(message.id, RescueStage.HELPING)
            // Work already accepted remains trackable even if the sender's data later expires.
            rescue(db, 101).setStage(message.id, RescueStage.DONE)
            assertEquals(message, db.dao().message(message.id))
            assertTrue(db.dao().pending().isEmpty())
            db.close()
            db = Room.databaseBuilder(context, SosDatabase::class.java, name).build()
            assertEquals(RescueStage.DONE, db.rescueDao().getCase(message.id)!!.stage)
            assertEquals("จุดนัดพบหน้าโรงเรียน", db.rescueDao().getCase(message.id)!!.note)
            rescue(db).setStage(message.id, RescueStage.NEW)
            assertEquals("จุดนัดพบหน้าโรงเรียน", db.rescueDao().getCase(message.id)!!.note)
            assertEquals(1, db.directDao().pending(author.nodeId).size)
        } finally { db.close(); context.deleteDatabase(name) }
    }

    @Test fun deliveredHistoryDoesNotBlockNewReply() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        try {
            seed(db)
            val repo = rescue(db)
            repo.setStage(message.id, RescueStage.ACCEPTED)
            val original = db.directDao().pending(author.nodeId).single()
            db.withTransaction {
                db.directDao().acknowledge(original.id, author.nodeId)
                repeat(10_000) { index ->
                    db.directDao().insert(original.copy(id = "history-$index", delivered = true))
                }
            }
            repo.setStage(message.id, RescueStage.NEW)
            assertEquals(1, db.directDao().pendingCount())
            assertTrue(db.directDao().pending(author.nodeId).single().text.startsWith("ยกเลิกการรับเคสแล้ว"))
        } finally { db.close() }
    }

    @Test fun releasingActiveCaseQueuesCancellationExactlyOnce() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        try {
            seed(db)
            val repo = rescue(db)
            repo.setStage(message.id, RescueStage.ACCEPTED)
            repo.setStage(message.id, RescueStage.HELPING)
            repo.setStage(message.id, RescueStage.NEW)
            repo.setStage(message.id, RescueStage.NEW)
            val queued = db.directDao().pending(author.nodeId)
            assertEquals(2, queued.size)
            assertEquals(1, queued.count { it.text.startsWith("ยกเลิกการรับเคสแล้ว") })
            assertEquals(RescueStage.NEW, db.rescueDao().getCase(message.id)!!.stage)
            assertEquals(message, db.dao().message(message.id))
        } finally { db.close() }
    }

    @Test fun staleOwnedDeletedAndSkippedStagesCannotBeClaimed() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SosDatabase::class.java).build()
        try {
            seed(db)
            val repo = rescue(db)
            assertTrue(runCatching { repo.setStage(message.id, RescueStage.HELPING) }.isFailure)
            assertTrue(runCatching { repo.setStage(message.id, RescueStage.DONE) }.isFailure)
            for (blocked in listOf(message.copy(expiresAt = 50), message.copy(active = false), message.copy(mine = true), message.copy(deleted = true))) {
                db.dao().updateMessage(blocked)
                assertTrue(runCatching { repo.setStage(message.id, RescueStage.ACCEPTED) }.isFailure)
            }
            db.dao().updateMessage(message)
            db.dao().updateUser(db.dao().user()!!.copy(rescuer = false))
            assertTrue(runCatching { repo.setStage(message.id, RescueStage.ACCEPTED) }.isFailure)
            assertTrue(runCatching { repo.saveNote(message.id, "x".repeat(501)) }.isFailure)
            assertNull(db.rescueDao().getCase(message.id))
            assertEquals(0, db.directDao().count())
        } finally { db.close() }
    }

    @Test fun caseLogsStayInsideTheirAccountWorkspace() = runBlocking {
        val namespace = "rescue-isolation-${UUID.randomUUID()}"
        val stores = AccountWorkspaces(context, namespace)
        val first = "$namespace-one"; val second = "$namespace-two"
        try {
            val a = stores.database(first); val b = stores.database(second)
            seed(a); seed(b)
            rescue(a).setStage(message.id, RescueStage.ACCEPTED)
            rescue(a).saveNote(message.id, "บันทึกเฉพาะบัญชีแรก")
            assertNull(b.rescueDao().getCase(message.id))
            assertEquals(0, b.directDao().count())
            assertEquals(RescueStage.ACCEPTED, a.rescueDao().getCase(message.id)!!.stage)
        } finally { stores.close(); context.deleteDatabase("sos-$first.db"); context.deleteDatabase("sos-$second.db") }
    }
}
