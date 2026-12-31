package com.supertaku.gamachan.widget

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performTextInput
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.plan.newPlanned
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the widget's typing bar leaves for the app itself. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class QuickAddFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }

    private fun askForTheForm() = compose.runOnUiThread {
        test.app.asked = Asked.Open(Form.Entry(EntryDraft(date = LocalDate.now().toEpochDay())))
    }

    @Test
    fun aScreenWithNothingToLoseIsClosedForWhatWasAsked() {
        test.setUp()
        test.press("settings")
        test.waitFor("screen_Settings")

        askForTheForm()

        test.waitFor("screen_Entry")
        assertEquals(null, test.app.asked)
    }

    @Test
    fun aFormThatIsBeingFilledInComesFirst() {
        test.setUp()
        test.openForm()
        test.field("amount").performTextInput("125")

        askForTheForm()
        compose.waitForIdle()

        test.field("amount").assertTextContains("125", substring = true)
        test.click("close")
        test.click("discard")
        // Its turn has come.
        compose.waitUntil(10_000) { test.app.asked == null }
        test.waitFor("screen_Entry")
        test.node("amount").assertTextContains("", substring = true)
    }

    @Test
    fun homeAsksWhetherAnEntryFromTheWidgetPaidABill() {
        test.setUp()
        val cash = test.book().accounts.first { it.name == "Cash" }
        val food = test.book().accounts.first { it.name == "Food" }
        val today = LocalDate.now()
        val id = test.read {
            val store = test.app.store
            val bill = newPlanned(store.accounts(), today)
                .copy(name = "Internet", amount = "1500", categoryId = food.id, accountId = cash.id, due = today.toEpochDay())
            store.savePlanned(bill.toRow())
            val event = Event.Expense(Account(cash.id, cash.kind), Account(food.id, food.kind), 500_00)
            store.add(today, event, "internet").id
        }
        compose.runOnUiThread { test.app.preferences.toAsk = setOf(id) }

        test.waitFor("unasked")
        test.press("unasked_0")

        test.waitForGone("unasked")
        compose.waitUntil(10_000) { test.book().plans.settled.any { it.transactionId == id } }
        // Undo only takes the mark away. The entry stays.
        test.click("undo")
        compose.waitUntil(10_000) { test.book().plans.settled.isEmpty() }
        assertTrue(test.book().entries.any { it.transaction.id == id })
    }

    @Test
    fun anEntryThatFitsNoBillIsNotAskedAbout() {
        test.setUp()
        val last = test.book().entries.maxOf { it.transaction.id }
        compose.runOnUiThread { test.app.preferences.toAsk = setOf(last) }

        compose.waitUntil(10_000) { test.app.preferences.toAsk.isEmpty() }
        assertFalse(test.shown("unasked"))
    }
}
