package com.supertaku.gamachan.lock

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The app lock through the whole app. The phone's question is answered by the test. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class LockFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }
    private val phone = FakePhoneLock()
    private var now = 0L

    private fun start() {
        test.app.lock.phone = phone
        test.app.lock.clock = { now }
        compose.runOnUiThread { test.app.lock.look(compose.activity) }
        test.setUp()
    }

    private fun lockOn() = test.read { test.app.store.settings().appLock }

    private fun answer(passed: Boolean) = compose.runOnUiThread { phone.answer(passed) }

    private fun turnOn() {
        test.press("settings")
        test.field("settings_lock").performClick()
        answer(true)
        compose.waitUntil(10_000) { lockOn() }
        test.click("close")
        test.waitFor("screen_Home")
    }

    private fun awayFor(millis: Long) {
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        now += millis
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
    }

    @Test
    fun turningItOnAsksFirstAndDoesNotShutTheOwnerOut() {
        start()
        test.press("settings")
        test.field("settings_lock").performClick()
        compose.waitForIdle()
        assertEquals(listOf("Turn on app lock"), phone.questions)
        assertFalse(lockOn())

        answer(false)
        compose.waitForIdle()
        assertFalse(lockOn())

        test.field("settings_lock").performClick()
        answer(true)
        compose.waitUntil(10_000) { lockOn() }
        test.waitFor("screen_Settings")
        assertFalse(test.shown("screen_Lock"))
    }

    @Test
    fun afterTimeAwayNothingShowsUntilUnlockedAndTheFormIsKept() {
        start()
        turnOn()
        test.openForm()
        test.waitFor("screen_Entry")
        test.field("amount").performTextInput("125")

        awayFor(LOCK_GRACE_MILLIS + 1)
        test.waitFor("screen_Lock")
        assertFalse(test.shown("screen_Entry"))
        assertFalse(test.shown("amount"))
        assertFalse(test.shown("screen_Home"))
        // The phone's own box opens only after a tap.
        compose.waitForIdle()
        assertEquals(listOf("Turn on app lock"), phone.questions)
        test.click("unlock")
        compose.waitUntil(10_000) { phone.questions.last() == "Unlock Gama-chan" }

        answer(false)
        test.waitFor("screen_Lock")
        test.click("unlock")
        answer(true)
        test.waitFor("screen_Entry")
        test.field("amount").assertTextContains("125", substring = true)
    }

    @Test
    fun aShortTripAwayDoesNotAsk() {
        start()
        turnOn()
        awayFor(5_000)
        compose.waitForIdle()
        assertFalse(test.shown("screen_Lock"))
        assertEquals(1, phone.questions.size)
    }

    @Test
    fun aPhoneThatLostItsScreenLockStillOpensAndSaysSo() {
        start()
        turnOn()
        phone.set = false
        awayFor(LOCK_GRACE_MILLIS + 1)

        test.waitFor("lock_paused")
        assertFalse(test.shown("screen_Lock"))
        test.press("settings")
        test.field("settings_lock").performClick()
        compose.waitUntil(10_000) { !lockOn() }
    }
}
