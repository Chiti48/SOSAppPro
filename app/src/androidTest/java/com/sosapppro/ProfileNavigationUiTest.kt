package com.sosapppro

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.sosapppro.data.UserEntity
import com.sosapppro.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class ProfileNavigationUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val profile = UserEntity(localUuid = "profile-device-test", nodeId = "test-node", displayName = "Posade",
        createdAt = 1, updatedAt = 1)

    private fun wake() = compose.activityRule.scenario.onActivity {
        it.setTurnScreenOn(true); it.setShowWhenLocked(true)
        it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun screenshot(name: String) {
        compose.waitForIdle()
        File(compose.activity.getExternalFilesDir(null), "profile-$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun profilePagesKeepDraftAcrossBackAndRestoreAndOnlyShowTheirOwnControls() {
        wake()
        var savedName = ""
        var user by mutableStateOf(profile)
        val actions = SosActions({}, {}, {}, {}, {}, { name, rescuer ->
            savedName = name; user = user.copy(displayName = name, rescuer = rescuer, revision = user.revision + 1)
        }, {}, {}, { _, _, _ -> }, {}, {})
        val restoration = StateRestorationTester(compose)
        restoration.setContent { SosTheme {
            SosAppScreen(user, emptyList(), emptyList(), emptyList(), false, true, false,
                null, false, remember { SnackbarHostState() }, actions, initialTab = 3, accountLabel = "demo@example.test")
        } }
        compose.onNodeWithTag("profile-edit").assertIsDisplayed()
        compose.onNodeWithTag("profile-name").assertDoesNotExist()
        compose.onNodeWithTag("delete-account").assertDoesNotExist()
        screenshot("overview")
        compose.onNodeWithTag("profile-edit").performClick()
        compose.onNodeWithTag("profile-name").assertIsDisplayed().performTextReplacement("New name")
        compose.onNodeWithTag("save-profile").assertIsEnabled()
        compose.onNodeWithTag("nav-3").assertDoesNotExist()
        compose.onNodeWithTag("profile-back").performClick()
        compose.onNodeWithTag("profile-edit").performClick()
        compose.onNodeWithTag("profile-name").assertTextContains("New name")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("profile-page-edit").assertExists()
        compose.onNodeWithTag("profile-name").assertTextContains("New name")
        compose.onNodeWithTag("save-profile").performClick()
        compose.runOnIdle { assertEquals("New name", savedName) }
        compose.onNodeWithTag("save-profile").assertIsNotEnabled()
        screenshot("edit")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("profile-account").performClick()
        compose.onNodeWithTag("profile-name").assertDoesNotExist()
        compose.onNodeWithText("ออกจากบัญชี / เปลี่ยนบัญชี").assertIsDisplayed()
        screenshot("account")
        compose.onNodeWithTag("profile-back").performClick()
        compose.onNodeWithTag("profile-device").performClick()
        compose.onNodeWithTag("delete-account").assertDoesNotExist()
        compose.onNodeWithText(profile.localUuid).assertDoesNotExist()
        compose.onNodeWithTag("profile-device-id-toggle").performClick()
        compose.onNodeWithText(profile.localUuid).assertIsDisplayed()
        screenshot("device")
        compose.onNodeWithTag("profile-back").performClick()
        compose.onNodeWithTag("nav-3").assertIsSelected()
    }

    @Test fun accountDeepLinkKeepsConfirmationAndNotificationCanLeaveSubpage() {
        wake()
        var deletions = 0
        var chatSignal by mutableIntStateOf(0)
        val actions = SosActions({}, {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _, _ -> }, {}, {},
            deleteAccount = { deletions++ })
        compose.setContent { SosTheme {
            SosAppScreen(profile, emptyList(), emptyList(), emptyList(), false, true, false,
                null, false, remember { SnackbarHostState() }, actions, initialTab = 3,
                initialProfilePage = ProfilePage.ACCOUNT, chatOpenSignal = chatSignal,
                chatContent = { Text("Chat opened") })
        } }
        compose.onNodeWithTag("profile-page-account").assertExists()
        compose.onNodeWithTag("delete-account").performClick()
        compose.onNodeWithTag("confirm-delete-account").assertExists()
        compose.runOnIdle { assertEquals(0, deletions) }
        compose.onNodeWithTag("cancel-delete-account").performClick()
        compose.runOnIdle { assertEquals(0, deletions); chatSignal++ }
        compose.onNodeWithText("Chat opened").assertIsDisplayed()
        compose.onNodeWithTag("nav-4").assertIsSelected()
        compose.onNodeWithTag("nav-3").performClick()
        compose.onNodeWithTag("profile-edit").assertIsDisplayed()
    }
}
