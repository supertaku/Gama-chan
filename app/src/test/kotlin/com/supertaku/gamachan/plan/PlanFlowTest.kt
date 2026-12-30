package com.supertaku.gamachan.plan

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.engine.Event
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A bill added on the Plan tab and paid, and a payday confirmed from the log bar. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class PlanFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }

    @Before
    fun setUp() = test.setUp()

    /** Entries after the three opening balances of setup. */
    private fun added() = test.book().entries.drop(3)

    @Test
    fun aBillAddedOnThePlanTabIsPaidFromThere() {
        compose.onNodeWithText("Plan").performClick()
        test.press("add_planned")
        test.click("choose_bill")
        test.waitFor("screen_Planned")
        test.field("planned_name").performTextInput("Internet")
        test.field("planned_amount").performTextInput("1699")
        test.field("account_${test.id("Cash")}").performClick()
        test.click("save")
        test.waitForGone("screen_Planned")

        val id = test.book().plans.planned.single().id
        val row = "due_${id}_${LocalDate.now().toEpochDay()}"
        test.press(row)
        test.waitFor("screen_Bill")
        test.click("save")
        test.waitForGone("screen_Bill")

        assertEquals(1_699_00L, (added().single().transaction.event as Event.Expense).amount)
        test.waitForGone(row)

        // Undo takes back the entry and leaves the bill waiting.
        test.click("undo")
        test.waitFor(row)
        assertEquals(emptyList<Any>(), added())
    }

    @Test
    fun aSalaryTypedInTheBarConfirmsThePaydayAndAsksForTheSplit() {
        // The next payday is moved to tomorrow, so that today it is near enough to be offered.
        val scheduled = test.read {
            val store = test.app.store
            val next = store.snapshot().paydays().next(store.ledger(), LocalDate.now())!!
            store.changePayday(next.scheduled, LocalDate.now().plusDays(1))
            next.scheduled
        }
        test.waitFor("log_bar")
        test.node("log_bar").performTextInput("sweldo 15000 BDO")
        test.click("log_send")
        test.waitFor("screen_Confirm")
        test.waitFor("offer_0_0")
        test.field("offer_0_0").performClick()
        test.click("save")

        test.waitFor("screen_Split")
        test.waitFor("mascot")
        test.node("mascot").assertTextContains("Hatiin na natin?", substring = true)
        test.field("split_bills").performTextInput("5000")
        test.click("save")
        test.waitForGone("screen_Split")

        val book = test.book()
        assertEquals(5_000_00L, book.plans.split?.bills)
        assertEquals(10_000_00L, book.plans.split?.spending)
        val paid = book.plans.paydays.single { it.scheduled == scheduled.toEpochDay() }.transactionId
        assertEquals(added().single().transaction.id, paid)

        test.click("undo")
        compose.waitUntil(10_000) { added().isEmpty() }
        assertEquals(null, test.book().plans.split)
    }
}
