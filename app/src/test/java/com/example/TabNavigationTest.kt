package com.example

import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.google.common.util.concurrent.Futures
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class TabNavigationTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private fun launchMainActivity(): ActivityScenario<MainActivity> {
        val app = ApplicationProvider.getApplicationContext<SonoraApplication>()
        app.playerController.controllerFutureFactoryForTest = {
            Futures.immediateFailedFuture(IllegalStateException("Test bypass service bind"))
        }
        return ActivityScenario.launch(MainActivity::class.java).also {
            waitForTagDisplayed("home_screen")
        }
    }

    private fun drainMain() {
        composeRule.waitForIdle()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeRule.waitForIdle()
    }

    private fun clickTag(tag: String) {
        drainMain()
        composeRule.onNodeWithTag(tag)
            .assertIsDisplayed()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        drainMain()
    }

    private fun waitForTagDisplayed(tag: String, timeoutMs: Long = 5_000L) {
        try {
            composeRule.waitUntil(timeoutMillis = timeoutMs) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                runCatching {
                    composeRule.onNodeWithTag(tag).assertIsDisplayed()
                }.isSuccess
            }
            drainMain()
        } catch (t: Throwable) {
            val tree = runCatching { composeRule.onRoot(useUnmergedTree = true).printToString() }.getOrElse { it.toString() }
            throw AssertionError("Timeout waiting for tag='$tag' displayed. Tree:\n$tree", t)
        }
    }

    private fun waitForTagRemoved(tag: String, timeoutMs: Long = 5_000L) {
        try {
            composeRule.waitUntil(timeoutMillis = timeoutMs) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
            }
            drainMain()
        } catch (t: Throwable) {
            val tree = runCatching { composeRule.onRoot(useUnmergedTree = true).printToString() }.getOrElse { it.toString() }
            throw AssertionError("Timeout waiting for tag='$tag' removed. Tree:\n$tree", t)
        }
    }

    @Test
    fun `home to settings then tap home tab returns to home root`() {
        val scenario = launchMainActivity()
        try {
            composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("tab_home").assertIsSelected()

            // Open profile menu -> Settings (using semantic click if touch is intercepted by PullToRefreshBox in Robolectric)
            composeRule.onNodeWithTag("home_profile_menu_button")
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            drainMain()
            waitForTagDisplayed("profile_menu_settings_button")
            composeRule.onNodeWithTag("profile_menu_settings_button")
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            waitForTagDisplayed("settings_screen")
            composeRule.onNodeWithTag("tab_home").assertIsSelected()

            // Tap Home tab from Settings
            clickTag("tab_home")
            waitForTagDisplayed("home_screen")
            waitForTagRemoved("settings_screen")
            composeRule.onNodeWithTag("tab_home").assertIsSelected()

            // Re-tap active Home tab (scroll-to-top path) stays on Home safely
            clickTag("tab_home")
            composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
        } finally {
            scenario.close()
        }
    }

    @Test
    fun `library to settings then home then library opens library root not settings`() {
        val scenario = launchMainActivity()
        try {
            // Switch to Library tab
            clickTag("tab_library")
            waitForTagDisplayed("library_screen")
            composeRule.onNodeWithTag("tab_library").assertIsSelected()

            // Open Settings from Library
            clickTag("library_settings_button")
            waitForTagDisplayed("settings_screen")
            // Library tab remains highlighted while inside Library -> Settings
            composeRule.onNodeWithTag("tab_library").assertIsSelected()
            composeRule.onNodeWithTag("tab_home").assertIsNotSelected()

            // Tap Home tab from Library -> Settings
            clickTag("tab_home")
            waitForTagDisplayed("home_screen")
            waitForTagRemoved("settings_screen")
            composeRule.onNodeWithTag("tab_home").assertIsSelected()

            // Tap Library tab again -> must show Library root, not Settings
            clickTag("tab_library")
            waitForTagDisplayed("library_screen")
            waitForTagRemoved("settings_screen")
            composeRule.onNodeWithTag("tab_library").assertIsSelected()
        } finally {
            scenario.close()
        }
    }

    @Test
    fun `library to settings then switch to explore then back to library opens library root`() {
        val scenario = launchMainActivity()
        try {
            clickTag("tab_library")
            waitForTagDisplayed("library_screen")

            clickTag("library_settings_button")
            waitForTagDisplayed("settings_screen")

            // Switch to another non-Home tab (Explore) from Library -> Settings
            clickTag("tab_explore")
            waitForTagDisplayed("explore_screen")
            composeRule.onNodeWithTag("tab_explore").assertIsSelected()

            // Return to Library -> must be Library root, not Settings
            clickTag("tab_library")
            waitForTagDisplayed("library_screen")
            waitForTagRemoved("settings_screen")
            composeRule.onNodeWithTag("tab_library").assertIsSelected()
        } finally {
            scenario.close()
        }
    }
}
