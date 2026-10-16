package com.sosapppro

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.sosapppro.ui.*
import org.junit.Rule
import org.junit.Test

class TabNavigationUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun swipesFollowTabOrderRespectEdgesAndIgnoreShortOrVerticalDrags() {
        compose.activityRule.scenario.onActivity {
            it.setTurnScreenOn(true); it.setShowWhenLocked(true)
            it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val actions = SosActions({}, {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _, _ -> }, {}, {})
        compose.setContent { SosTheme {
            SosAppScreen(null, emptyList(), emptyList(), emptyList(), false, false, false,
                null, false, remember { SnackbarHostState() }, actions, chatContent = { Text("รายการแชตทดสอบ") })
        } }
        compose.activityRule.scenario.onActivity {
            androidx.core.view.WindowInsetsControllerCompat(it.window, it.window.decorView)
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime())
        }
        compose.waitForIdle()
        val content = compose.onNodeWithTag("tab-content")
        compose.onNodeWithTag("nav-0").assertIsSelected()
        content.performTouchInput { swipeRight() }
        compose.onNodeWithTag("nav-0").assertIsSelected()
        content.performTouchInput { swipe(Offset(width * 0.7f, height * 0.3f), Offset(width * 0.65f, height * 0.3f)) }
        compose.onNodeWithTag("nav-0").assertIsSelected()
        content.performTouchInput { swipeUp() }
        compose.onNodeWithTag("nav-0").assertIsSelected()
        for (page in listOf(4, 1, 2, 3)) {
            content.performTouchInput { swipeLeft() }
            compose.onNodeWithTag("nav-$page").assertIsSelected()
        }
        content.performTouchInput { swipeLeft() }
        compose.onNodeWithTag("nav-3").assertIsSelected()
        for (page in listOf(2, 1, 4, 0)) {
            content.performTouchInput { swipeRight() }
            compose.onNodeWithTag("nav-$page").assertIsSelected()
        }
        compose.onNodeWithTag("nav-2").performClick().assertIsSelected()
        content.performTouchInput { swipeRight() }
        compose.onNodeWithTag("nav-1").assertIsSelected()
        compose.onNodeWithTag("open-settings").performScrollTo().performClick()
        content.performTouchInput { swipeLeft() }
        compose.onNodeWithTag("settings-back").assertExists().performClick()
        compose.onNodeWithTag("nav-1").assertIsSelected()
    }
}
