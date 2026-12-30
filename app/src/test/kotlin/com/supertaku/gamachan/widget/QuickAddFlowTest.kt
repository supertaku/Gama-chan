package com.supertaku.gamachan.widget

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performTextInput
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a press of the widget does to the app that is open. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class QuickAddFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }

    private fun pressWidget() {
        compose.runOnUiThread { test.app.quickAdd = true }
        compose.waitForIdle()
        compose.waitUntil(10_000) { !test.app.quickAdd }
        compose.waitForIdle()
    }

    @Test
    fun aScreenWithNothingToLoseIsClosedForTheLogBar() {
        test.setUp()
        test.press("settings")
        test.waitFor("screen_Settings")

        pressWidget()

        test.waitFor("screen_Home")
        test.node("log_bar").assertIsFocused()
    }

    @Test
    fun aFormThatIsBeingFilledInIsLeftAsItIs() {
        test.setUp()
        test.click("add_entry")
        test.waitFor("screen_Entry")
        test.field("amount").performTextInput("125")

        pressWidget()

        assertTrue(test.shown("screen_Entry"))
        assertFalse(test.shown("screen_Home"))
        test.field("amount").assertTextContains("125", substring = true)
    }
}
