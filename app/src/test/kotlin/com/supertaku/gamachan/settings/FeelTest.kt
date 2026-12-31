package com.supertaku.gamachan.settings

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Shaking and the two kinds of sounds, turned off in Settings. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class FeelTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val test by lazy { TestApp(compose) }

    @Test
    fun shakingAndSoundsAreKept() {
        test.setUp()
        test.press("settings")
        test.field("settings_shake").assertIsOn().performClick()
        test.field("settings_shake").assertIsOff()
        // Icons and buttons are turned off apart, on a page of their own.
        test.press("settings_sounds")
        test.waitFor("screen_Sounds")
        test.field("settings_icon_sounds").assertIsOn().performClick()
        test.field("settings_icon_sounds").assertIsOff()
        test.field("settings_button_sounds").assertIsOn()
        test.press("close")
        test.waitFor("settings_sounds")
        compose.onNodeWithText("Buttons only").assertExists()
        val kept = Preferences(test.app)
        assertEquals(listOf(false, false, true), listOf(kept.shake, kept.iconSounds, kept.buttonSounds))
    }
}
