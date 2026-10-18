package com.sosapppro

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.sosapppro.cloud.CloudBackend
import com.sosapppro.chat.DirectMessage
import com.sosapppro.chat.DirectRoom
import com.sosapppro.data.AccountWorkspaces
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AccountDeletionTest {
    @Test fun googleAccountCanRegisterAgainAndWrongGoogleAccountCannotDeleteIt() = runBlocking {
        assumeTrue(BuildConfig.CLOUD_MODE == "EMULATOR")
        val context = ApplicationProvider.getApplicationContext<SOSApplication>()
        val graph = context.graph
        graph.initialize()
        graph.repository.dao.activeSos()?.let { graph.repository.cancelSos(it.id) }
        graph.signOut()
        // Fake provider tokens are accepted only by the local Auth emulator.
        val suffix = UUID.randomUUID().toString()
        val token = """{"sub":"google-$suffix","email":"google-$suffix@example.test","email_verified":true}"""
        val otherToken = """{"sub":"other-$suffix","email":"other-$suffix@example.test","email_verified":true}"""
        val other = CloudBackend(context, "deletion-other-$suffix")
        other.signInGoogleToken(otherToken)
        graph.signIn { graph.cloud.signInGoogleToken(token) }
        val uid = graph.cloud.auth!!.currentUser!!.uid
        val original = graph.session
        try {
            try { graph.deleteAccount(uid, GoogleAuthProvider.getCredential(otherToken, null)); fail("Wrong Google identity") }
            catch (_: FirebaseAuthException) { }
            assertSame(original, graph.session)
            assertEquals(uid, graph.cloud.auth!!.currentUser!!.uid)
            graph.deleteAccount(uid, GoogleAuthProvider.getCredential(token, null))
            assertNull(graph.cloud.auth!!.currentUser)
            graph.signIn { graph.cloud.signInGoogleToken(token) }
            val freshUid = graph.cloud.auth!!.currentUser!!.uid
            assertNotEquals(uid, freshUid)
            assertNotEquals(original.id, graph.session.id)
            graph.deleteAccount(freshUid, GoogleAuthProvider.getCredential(token, null))
        } finally { other.auth!!.currentUser?.delete()?.await() }
    }

    @Test fun deletionRequiresOwnerThenAllowsSameEmailToRegisterAsFreshAccount() = runBlocking {
        assumeTrue(BuildConfig.CLOUD_MODE == "EMULATOR")
        val context = ApplicationProvider.getApplicationContext<SOSApplication>()
        val graph = context.graph
        graph.initialize()
        graph.repository.dao.activeSos()?.let { graph.repository.cancelSos(it.id) }
        graph.signOut()
        val email = "delete-${UUID.randomUUID()}@example.test"
        val password = "test-delete-123"
        graph.signIn { graph.cloud.emailSignIn(email, password, true) }
        val original = graph.session
        val uid = graph.cloud.auth!!.currentUser!!.uid
        val originalUser = graph.repository.dao.user()!!
        graph.repository.saveProfile("Delete me", false)
        original.directChat.dao.saveRoom(DirectRoom("peer", "Private room", 1))
        original.directChat.dao.insert(DirectMessage("private-delete", "peer", "Private message", 1, 1, true, "signed"))
        val file = File(context.filesDir, "chat_uploads/${original.id}/private.txt").apply {
            parentFile!!.mkdirs(); writeText("private attachment")
        }
        val credential = EmailAuthProvider.getCredential(email, password)
        val sos = graph.repository.saveSos("Active request", null)
        try { graph.deleteAccount(uid, credential); fail("Active SOS must block deletion") }
        catch (_: IllegalStateException) { }
        assertEquals(uid, graph.cloud.auth!!.currentUser!!.uid)
        graph.repository.cancelSos(sos)
        original.liveLocation.target.value = com.sosapppro.location.ShareTarget("cloud", "room")
        try { graph.deleteAccount(uid, credential); fail("Live location must block deletion") }
        catch (_: IllegalStateException) { }
        finally { original.liveLocation.target.value = null }
        assertEquals(uid, graph.cloud.auth!!.currentUser!!.uid)
        try { graph.deleteAccount(uid, EmailAuthProvider.getCredential(email, "incorrect-password")); fail("Wrong password") }
        catch (_: FirebaseAuthException) { }
        assertSame(original, graph.session)
        assertEquals("Delete me", graph.repository.dao.user()!!.displayName)
        assertTrue(file.exists())
        try { graph.deleteAccount("another-account", credential); fail("Changed account must block deletion") }
        catch (_: IllegalStateException) { }
        assertEquals(uid, graph.cloud.auth!!.currentUser!!.uid)

        graph.deleteAccount(uid, credential)
        assertNull(graph.cloud.auth!!.currentUser)
        assertFalse(original.scope.coroutineContext[kotlinx.coroutines.Job]!!.isActive)
        assertNotEquals(original.id, graph.session.id)
        assertNull(graph.repository.dao.user()!!.cloudUid)
        assertNull(original.repository.dao.user())
        assertNull(original.repository.dao.message(sos))
        assertNull(original.directChat.dao.message("private-delete"))
        assertFalse(file.exists())
        assertNull(AccountWorkspaces(context).account(uid))

        try { graph.signIn { graph.cloud.emailSignIn(email, password, false) }; fail("Deleted credentials cannot sign in") }
        catch (_: FirebaseAuthException) { }
        graph.signIn { graph.cloud.emailSignIn(email, password, true) }
        val newUid = graph.cloud.auth!!.currentUser!!.uid
        assertNotEquals(uid, newUid)
        assertNotEquals(original.id, graph.session.id)
        assertNotEquals(originalUser.localUuid, graph.repository.dao.user()!!.localUuid)
        assertNotEquals(originalUser.nodeId, graph.repository.dao.user()!!.nodeId)
        assertNull(graph.repository.dao.message(sos))
        assertNull(graph.directChat.dao.message("private-delete"))
        graph.deleteAccount(newUid, credential)
    }
}
