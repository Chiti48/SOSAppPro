package com.sosapppro

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sosapppro.chat.*
import com.sosapppro.data.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AccountWorkspaceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun guestAdoptionAndAccountIsolationSurviveReopening() = runBlocking {
        val namespace = "account-test-${UUID.randomUUID()}"
        var stores = AccountWorkspaces(context, namespace)
        val ids = mutableSetOf(stores.legacyId)
        try {
            stores.initialize()
            val guestId = stores.guest()
            val repoA = SosRepository(stores.database(guestId), stores.identity(guestId))
            val guest = repoA.initialize()
            repoA.saveProfile("Account A", false)
            val sos = repoA.saveSos("A private SOS", null)
            repoA.cancelSos(sos)
            stores.database(guestId).directDao().saveRoom(DirectRoom("peer", "A's peer", 1))
            stores.database(guestId).directDao().insert(DirectMessage("private-a", "peer", "A text", 1, 1, true, "signed"))
            stores.database(guestId).chatDao().saveRoom(ChatRoomEntity("uid-a", "room-a", "Cloud A", "uid-a", 1, 1))
            val a = stores.select("uid-a", true)
            assertEquals(guestId, a)
            repoA.bindCloud("uid-a")
            val b = stores.select("uid-b", true); ids += b
            val repoB = SosRepository(stores.database(b), stores.identity(b))
            val userB = repoB.initialize(); repoB.bindCloud("uid-b")
            assertNotEquals(guest.nodeId, userB.nodeId)
            assertNotEquals(guest.localUuid, userB.localUuid)
            assertNull(repoB.dao.message(sos))
            assertNull(repoB.dao.outbox("MESSAGE:$sos"))
            assertNull(stores.database(b).directDao().message("private-a"))
            assertNull(stores.database(b).chatDao().room("uid-a", "room-a"))
            ids += stores.guest()
            stores.close()
            stores = AccountWorkspaces(context, namespace)
            stores.initialize()
            assertEquals(a, stores.select("uid-a", true))
            val restored = SosRepository(stores.database(a), stores.identity(a))
            assertEquals(guest.nodeId, restored.initialize().nodeId)
            assertEquals("Account A", restored.dao.user()!!.displayName)
            assertNotNull(restored.dao.message(sos))
            assertNotNull(restored.dao.outbox("MESSAGE:$sos"))
            assertEquals("A text", stores.database(a).directDao().message("private-a")!!.text)
            assertNotNull(stores.database(a).chatDao().room("uid-a", "room-a"))
        } finally {
            stores.close(); ids.forEach { context.deleteDatabase("sos-$it.db") }
            context.getSharedPreferences(namespace, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test fun upgradeKeepsBoundLegacyDataWithItsOwnerEvenWhileLoggedOut() = runBlocking {
        val namespace = "upgrade-test-${UUID.randomUUID()}"
        val stores = AccountWorkspaces(context, namespace)
        var guest: String? = null
        try {
            val old = SosRepository(stores.database(stores.legacyId), stores.identity(stores.legacyId))
            val before = old.initialize(); old.bindCloud("existing-owner")
            old.saveProfile("Existing profile", true)
            stores.initialize(); guest = stores.select(null, false)
            assertNotEquals(stores.legacyId, guest)
            assertEquals(stores.legacyId, stores.select("existing-owner", true))
            assertEquals(before.localUuid, old.dao.user()!!.localUuid)
            assertEquals("Existing profile", old.dao.user()!!.displayName)
        } finally {
            stores.close(); context.deleteDatabase("sos-${stores.legacyId}.db")
            guest?.let { context.deleteDatabase("sos-$it.db") }
            context.getSharedPreferences(namespace, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test fun interruptedAdoptionKeepsReservedWorkspaceForTheRightAccount() = runBlocking {
        val namespace = "interrupted-test-${UUID.randomUUID()}"
        var stores = AccountWorkspaces(context, namespace)
        var nextGuest: String? = null
        try {
            stores.initialize()
            val original = stores.guest()
            SosRepository(stores.database(original), stores.identity(original)).initialize()
            assertEquals(original, stores.select("a", true))
            nextGuest = stores.guest()
            stores.close() // Process died before bindCloud.
            stores = AccountWorkspaces(context, namespace)
            stores.initialize()
            assertNotEquals(original, stores.select(null, false))
            assertEquals(original, stores.select("a", true))
            val repo = SosRepository(stores.database(original), stores.identity(original))
            repo.bindCloud("a")
            assertEquals("a", repo.dao.user()!!.cloudUid)
        } finally {
            stores.close(); context.deleteDatabase("sos-${stores.legacyId}.db")
            nextGuest?.let { context.deleteDatabase("sos-$it.db") }
            context.getSharedPreferences(namespace, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }
}
