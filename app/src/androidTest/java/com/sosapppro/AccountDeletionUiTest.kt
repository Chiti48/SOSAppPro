package com.sosapppro

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID
import java.io.File

class AccountDeletionUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun confirmCancelDeleteAndRegisterAgain() {
        assumeTrue(BuildConfig.CLOUD_MODE == "EMULATOR")
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("nav-3").fetchSemanticsNodes().isNotEmpty() }
        val graph = (compose.activity.application as SOSApplication).graph
        runBlocking { graph.repository.dao.activeSos()?.let { graph.repository.cancelSos(it.id) } }
        fun openAccount() {
            if (compose.onAllNodesWithTag("nav-3").fetchSemanticsNodes().isNotEmpty()) compose.onNodeWithTag("nav-3").performClick()
            if (compose.onAllNodesWithTag("profile-account").fetchSemanticsNodes().isNotEmpty())
                compose.onNodeWithTag("profile-account").performScrollTo().performClick()
        }
        openAccount()
        if (graph.cloud.auth!!.currentUser != null) {
            compose.onNodeWithText("ออกจากบัญชี / เปลี่ยนบัญชี").performScrollTo().performClick()
            compose.waitUntil(15_000) { compose.onAllNodesWithTag("auth-email").fetchSemanticsNodes().isNotEmpty() }
        }
        compose.onNodeWithTag("delete-account").assertDoesNotExist()
        val email = "delete-ui-${UUID.randomUUID()}@example.test"
        fun register() {
            compose.onNodeWithTag("auth-email").performScrollTo().performTextReplacement(email)
            compose.onNodeWithTag("auth-password").performScrollTo().performTextReplacement("test-delete-123")
            compose.onNodeWithText("สร้างบัญชี").performScrollTo().performClick()
            compose.waitUntil(20_000) { graph.cloud.auth!!.currentUser?.email == email &&
                runBlocking { graph.repository.dao.user()?.cloudUid == graph.cloud.auth!!.currentUser?.uid } }
            openAccount()
        }
        register()
        val uid = graph.cloud.auth!!.currentUser!!.uid
        compose.onNodeWithTag("delete-account").performScrollTo().performClick()
        compose.onNodeWithTag("confirm-delete-account").assertIsNotEnabled()
        val screenshot = File(compose.activity.getExternalFilesDir(null), "delete-account-confirmation.png")
        screenshot.outputStream().use {
            compose.onNodeWithTag("confirm-delete-account").onParent().onParent().captureToImage()
                .asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithTag("cancel-delete-account").performClick()
        assertEquals(uid, graph.cloud.auth!!.currentUser!!.uid)
        compose.onNodeWithTag("delete-account").performClick()
        compose.onNodeWithTag("delete-account-password").performTextInput("test-delete-123")
        compose.onNodeWithTag("confirm-delete-account").performClick()
        compose.waitUntil(20_000) { graph.cloud.auth!!.currentUser == null &&
            compose.onAllNodesWithTag("auth-email").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("delete-account").assertDoesNotExist()
        register()
        assertNotEquals(uid, graph.cloud.auth!!.currentUser!!.uid)
    }
}
