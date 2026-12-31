package com.supertaku.gamachan.guide

import android.app.Application
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.supertaku.gamachan.GamachanApplication
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.settings.Preferences
import com.supertaku.gamachan.settings.Theme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The guide, and the look and sound of the app, on real screens. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp")
class GuideTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val test = TestApp(compose)
    private val app: GamachanApplication = ApplicationProvider.getApplicationContext<Application>() as GamachanApplication

    @Test
    fun theGuideOpensOnceAndAgainFromSettings() {
        compose.runOnUiThread { app.preferences.guideSeen = false }
        // He greets by himself first; three taps go through that.
        test.waitFor("guide_greeting")
        assertTrue(!test.shown("guide_next"))
        repeat(3) { test.node("guide_greeting").performClick() }
        test.waitForGone("guide_greeting")
        repeat(6) {
            test.click("guide_next")
            compose.waitForIdle()
        }
        compose.onNodeWithText("Shake for dark mode").assertExists()
        test.click("guide_next")
        test.waitForGone("screen_Guide")
        assertTrue(app.preferences.guideSeen)

        test.setUp()
        test.press("settings")
        test.field("settings_guide").performClick()
        test.waitFor("guide_greeting")
        repeat(3) { test.node("guide_greeting").performClick() }
        test.waitForGone("guide_greeting")
        test.click("guide_skip")
        test.waitFor("screen_Settings")
    }

    @Test
    fun theWidgetGoesStraightToTypingFromTheGuide() {
        test.setUp()
        compose.runOnUiThread { app.guide = true }
        test.waitFor("screen_Guide")
        compose.runOnUiThread { app.quickAdd = true }
        test.waitForGone("screen_Guide")
        test.waitFor("log_bar")
    }

    @Test
    fun lightDarkShakingAndSoundsAreKept() {
        test.setUp()
        test.press("settings")
        test.field("theme_DARK").performClick()
        compose.waitUntil(10_000) { app.preferences.theme == Theme.DARK }
        test.field("settings_shake").assertIsOn().performClick()
        test.field("settings_shake").assertIsOff()
        test.field("settings_sounds").assertIsOn().performClick()
        test.field("settings_sounds").assertIsOff()
        val kept = Preferences(app)
        assertEquals(listOf(Theme.DARK, false, false), listOf(kept.theme, kept.shake, kept.sounds))
    }
}
