package com.sosapppro

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sosapppro.chat.CHAT_MIGRATION
import com.sosapppro.data.SosDatabase
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChatMigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SosDatabase::class.java)
    @Test fun migrationPreservesSosIdentityAndPendingQueue() {
        val name = "chat-migration-test"
        InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(name)
        helper.createDatabase(name, 1).apply {
            execSQL("INSERT INTO users VALUES(1,'device-keep','node-keep','Original','uid-keep',3,2,0,0,100,200)")
            execSQL("INSERT INTO messages VALUES('sos-keep','node-keep',2,'signed-original',1,1,0,100,200,99999,8,1,1)")
            execSQL("INSERT INTO outbox VALUES('MESSAGE:sos-keep','MESSAGE','sos-keep',2,'PENDING',1,NULL)")
            execSQL("INSERT INTO peer_receipts VALUES('sos-keep',1,'peer-keep',150)")
            close()
        }
        helper.runMigrationsAndValidate(name, 2, true, CHAT_MIGRATION).use { db ->
            db.query("SELECT localUuid,cloudUid FROM users").use { assertTrue(it.moveToFirst()); assertEquals("device-keep",it.getString(0)); assertEquals("uid-keep",it.getString(1)) }
            db.query("SELECT payload,active FROM messages").use { assertTrue(it.moveToFirst()); assertEquals("signed-original",it.getString(0)); assertEquals(1,it.getInt(1)) }
            db.query("SELECT revision FROM outbox").use { assertTrue(it.moveToFirst()); assertEquals(2,it.getInt(0)) }
            db.query("SELECT peerId FROM peer_receipts").use { assertTrue(it.moveToFirst()); assertEquals("peer-keep",it.getString(0)) }
            db.query("SELECT COUNT(*) FROM chat_messages").use { assertTrue(it.moveToFirst()); assertEquals(0,it.getInt(0)) }
        }
        InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(name)
    }
}
