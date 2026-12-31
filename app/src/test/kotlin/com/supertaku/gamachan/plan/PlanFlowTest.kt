package com.supertaku.gamachan.plan

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.changePayday
import com.supertaku.gamachan.data.saveGoal
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.goals.goals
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
        test.waitFor("screen_Planned")
        test.field("planned_name").performTextInput("Internet")
        test.field("planned_amount").performTextInput("1699")
        test.field("account_${test.id("Cash")}").performClick()
        test.click("save")
        test.waitForGone("screen_Planned")

        val id = test.book().plans.planned.single().id
        val row = "due_${id}_${LocalDate.now().toEpochDay()}"
        test.press(row)
        test.waitFor("screen_Money")
        test.click("save")
        test.waitForGone("screen_Money")

        assertEquals(1_699_00L, (added().single().transaction.event as Event.Expense).amount)
        test.waitForGone(row)

        // Undo takes back the entry and leaves the bill waiting.
        test.click("undo")
        test.waitFor(row)
        assertEquals(emptyList<Any>(), added())
    }

    @Test
    fun aSalaryTypedInTheBarConfirmsThePaydayAndFillsAGoal() {
        val today = LocalDate.now()
        // The next payday is moved to tomorrow, so that today it is near enough to be offered.
        val (scheduled, goal) = test.read {
            val store = test.app.store
            val goal = store.saveGoal(GoalRow(name = "Laptop", target = 40_000_00, perPayday = 1_000_00), today)
            val next = store.snapshot().paydays().next(store.ledger(), today)!!
            store.changePayday(next.scheduled, today.plusDays(1))
            next.scheduled to goal
        }
        test.openBar()
        test.node("log_bar").performTextInput("sweldo 15000 BDO")
        test.click("log_send")
        test.waitFor("screen_Confirm")
        test.waitFor("offer_0_0")
        test.field("offer_0_0").performClick()
        // What was planned is filled in, and can be changed.
        test.waitFor("card_0_goal_share_$goal")
        test.field("card_0_goal_share_$goal").performTextReplacement("1500")
        test.click("save")
        test.waitForGone("screen_Confirm")

        val book = test.book()
        val paid = book.plans.paydays.single { it.scheduled == scheduled.toEpochDay() }.transactionId
        assertEquals(added().single().transaction.id, paid)
        assertEquals(1_500_00L, book.goals().single().saved)

        test.click("undo")
        compose.waitUntil(10_000) { added().isEmpty() }
        assertEquals(0L, test.book().goals().single().saved)
    }

    @Test
    fun aDayOfTheCalendarListsWhatIsDueOnIt() {
        val today = LocalDate.now()
        val cash = test.id("Cash")
        val bills = test.id("Bills")
        test.read {
            test.app.store.savePlanned(
                PlannedRow(
                    name = "Water",
                    amount = 500_00,
                    firstDue = today.toEpochDay(),
                    repeats = Repeat.ONCE.code,
                    accountId = cash,
                    categoryId = bills,
                ),
            )
        }
        compose.onNodeWithText("Plan").performClick()
        test.press("day_${today.toEpochDay()}")
        test.waitFor("due_on_day")
        test.waitForGone("total_before")

        test.press("day_${today.toEpochDay()}")
        test.waitForGone("due_on_day")
        test.waitFor("total_before")
    }
}
