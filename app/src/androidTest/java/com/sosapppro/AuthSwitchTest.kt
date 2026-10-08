package com.sosapppro

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sosapppro.chat.*
import com.sosapppro.cloud.AccountRequired
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Uses only local Firebase emulators, never a real user's Google account. */
@RunWith(AndroidJUnit4::class)
class AuthSwitchTest {
    @Test fun switchAccountsRestoresHistoryAndBlocksActiveSosAndOldUploads() = runBlocking {
        assumeTrue(BuildConfig.CLOUD_MODE == "EMULATOR")
        val graph = ApplicationProvider.getApplicationContext<SOSApplication>().graph
        graph.initialize()
        graph.repository.dao.activeSos()?.let { graph.repository.cancelSos(it.id) }
        graph.signOut()
        val suffix = UUID.randomUUID().toString()
        val emailA = "a-$suffix@example.test"
        val emailB = "b-$suffix@example.test"
        val password = "test-only-123"
        graph.signIn { graph.cloud.emailSignIn(emailA, password, true) }
        val a = graph.session
        val userA = a.repository.dao.user()!!
        a.repository.saveProfile("Profile A", false)
        a.directChat.dao.saveRoom(DirectRoom("peer", "Peer A", 1))
        a.directChat.dao.insert(DirectMessage("private-$suffix", "peer", "Private A", 1, 1, true, "signed"))
        val sos = a.repository.saveSos("Account A SOS", null)
        try { graph.signOut(); fail("Must block logout with active SOS") } catch (_: IllegalStateException) { }
        assertSame(a, graph.session)
        assertEquals(userA.cloudUid, graph.cloud.auth!!.currentUser!!.uid)
        var authenticationCalled = false
        try { graph.signIn { authenticationCalled = true; "other" }; fail("Must block sign-in with active SOS") }
        catch (_: IllegalStateException) { }
        assertFalse(authenticationCalled)
        a.repository.cancelSos(sos)
        graph.signOut()
        assertNull(graph.cloud.auth!!.currentUser)
        assertFalse(a.scope.isActive)
        assertNull(graph.repository.dao.message(sos))
        graph.signIn { graph.cloud.emailSignIn(emailB, password, true) }
        val b = graph.session
        assertNotEquals(a.id, b.id)
        assertNotEquals(userA.nodeId, b.repository.dao.user()!!.nodeId)
        assertNull(b.repository.dao.message(sos))
        assertNull(b.directChat.dao.message("private-$suffix"))
        val oldEntry = com.sosapppro.data.OutboxEntity("MESSAGE:$sos", "MESSAGE", sos, 2)
        try { graph.cloud.upload(oldEntry, userA, a.repository.dao.message(sos)); fail("Old account upload must be rejected") }
        catch (_: AccountRequired) { }
        graph.signOut()
        graph.signIn { graph.cloud.emailSignIn(emailA, password, false) }
        assertEquals(a.id, graph.session.id)
        assertEquals(userA.nodeId, graph.repository.dao.user()!!.nodeId)
        assertEquals("Profile A", graph.repository.dao.user()!!.displayName)
        assertNotNull(graph.repository.dao.message(sos))
        assertEquals("Private A", graph.directChat.dao.message("private-$suffix")!!.text)
        val restored = graph.session
        try { graph.signIn { graph.cloud.emailSignIn(emailB, "incorrect-password", false) }; fail("Wrong password must fail") }
        catch (_: com.google.firebase.auth.FirebaseAuthException) { }
        assertSame(restored, graph.session)
        assertEquals(userA.cloudUid, graph.cloud.auth!!.currentUser!!.uid)
        graph.signOut()
    }
}
