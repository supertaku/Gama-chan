package com.supertaku.gamachan.widget

import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ActivityScenario
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.data.setAppLock
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.lock.FakePhoneLock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Typing over the home screen. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class QuickAddBarTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val test by lazy { TestApp(compose) }
    private var scenario: ActivityScenario<QuickAddActivity>? = null
    private lateinit var bar: QuickAddActivity

    @After
    fun close() {
        scenario?.close()
    }

    private fun pressWidget(locked: Boolean = false) {
        test.app.lock.phone = FakePhoneLock()
        test.save()
        test.read { test.app.store.setAppLock(locked) }
        scenario = ActivityScenario.launch(QuickAddActivity::class.java).also { it.onActivity { bar = it } }
        test.waitFor("log_bar")
    }

    // Asking what is shown lets the screen catch up, which only waiting does not.
    private fun gone() = compose.waitUntil(10_000) { bar.isFinishing || runCatching { test.shown("log_bar") }.isFailure || bar.isFinishing }

    private fun type(line: String) {
        test.node("log_bar").performTextInput(line)
        test.click("log_send")
    }

    @Test
    fun whatIsTypedIsSavedAndCanBeUndone() {
        pressWidget()
        type("- 80 coffee cash food")

        test.waitFor("snack")
        assertEquals(80_00L, (test.book().entries.last().transaction.event as Event.Expense).amount)
        test.click("undo")
        gone()
        assertEquals(3, test.book().entries.size)
    }

    @Test
    fun aTapOutsideClosesItAndAsksOnlyWhenSomethingIsTyped() {
        pressWidget()
        test.node("log_bar").performTextInput("coffee")
        test.click("outside")
        test.click("keep")
        assertTrue(test.shown("log_bar"))
        test.click("outside")
        test.click("discard")
        gone()
    }

    @Test
    fun nothingTypedClosesAtOnce() {
        pressWidget()
        test.click("outside")
        gone()
    }

    @Test
    fun aLockedPhoneSavesButGivesEveryFieldToTheApp() {
        pressWidget(locked = true)
        // What was bought before is not shown on the home screen.
        assertFalse(test.shown("usual_0"))
        // No account is said, which is asked for right there.
        type("- 80 coffee food")
        test.node("log_guide").assertTextEquals("Which account? Pick one")
        assertTrue(test.shown("log_bar"))
        // More than there is, so it has to be checked.
        test.node("log_bar").performTextReplacement("Transfer 6000 BDO Cash")
        test.click("log_send")
        test.waitFor("screen_Confirm")
        assertFalse(test.app.lock.unlocked)

        test.click("change_0")

        gone()
        val asked = test.app.asked as Asked.Open
        assertEquals("6,000", (asked.form as Form.Confirm).cards.single().draft.amount)
        assertEquals(3, test.book().entries.size)
    }

    @Test
    fun namesAreOfferedButNotWhatIsThereOverALockedPhone() {
        pressWidget(locked = true)
        test.node("log_bar").performTextInput("- 80 coffee Food ")
        test.waitFor("offer_name_Cash")
        assertTrue(compose.onAllNodesWithText("₱1,000").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun aSwipePutsTheMessageAway() {
        pressWidget()
        type("- 80 coffee cash food")
        test.waitFor("snack")
        test.node("snack").performTouchInput { swipeRight() }
        gone()
        assertEquals(4, test.book().entries.size)
    }

    @Test
    fun moreThanIsSafeAsksForTheBalanceRightThere() {
        pressWidget()
        type("- 700 party cash food")
        test.waitFor("screen_Overspending")
        test.field("real_balance_${test.id("Cash")}").performTextInput("300")
        test.click("save")
        test.waitFor("snack")
        assertEquals(4, test.book().entries.size)
    }

    @Test
    fun overALockedPhoneTheBalanceIsTypedInTheApp() {
        pressWidget(locked = true)
        type("- 700 party cash food")
        test.waitForGone("log_bar")
        gone()
        val step = (test.app.asked as Asked.Open).form as Form.Overspending
        assertEquals("700", (step.under as Form.Confirm).cards.single().draft.amount)
        assertEquals("", step.counts.single().typed)
        assertFalse(test.app.lock.unlocked)
        assertEquals(3, test.book().entries.size)
    }

    @Test
    fun whatALockedPhoneSavesIsKeptForHomeToAskAbout() {
        pressWidget(locked = true)
        type("- 150 internet cash food")

        test.waitFor("snack")
        val id = test.book().entries.maxOf { it.transaction.id }
        compose.waitUntil(10_000) { test.app.preferences.toAsk == setOf(id) }
        assertFalse(test.app.lock.unlocked)
    }
}
