package com.supertaku.gamachan.plan

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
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
        test.press("add_bill")
        test.waitFor("screen_Planned")
        test.field("planned_name").performTextInput("Internet")
        test.field("planned_amount").performTextInput("699")
        test.field("account_${test.id("Cash")}").performClick()
        test.click("save")
        test.waitForGone("screen_Planned")

        val id = test.book().plans.planned.single().id
        val row = "bill_$id"
        test.press(row)
        test.waitFor("screen_Money")
        test.click("save")
        test.waitForGone("screen_Money")

        assertEquals(699_00L, (added().single().transaction.event as Event.Expense).amount)
        val today = LocalDate.now()
        fun next() = test.book().bills(today).single().next?.date
        assertEquals(today.plusMonths(1), next())

        // Undo takes back the entry and leaves the bill waiting.
        test.click("undo")
        compose.waitUntil(10_000) { added().isEmpty() }
        assertEquals(today, next())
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
        test.node("log_bar").performTextInput("+ 15000 salary BDO")
        test.click("log_send")
        test.waitFor("screen_Confirm")
        test.waitFor("offer_0_0")
        test.field("offer_0_0").performClick()
        // What was planned is filled in, and can be changed.
        test.waitFor("screen_Sweldo")
        test.field("goal_share_$goal").performTextReplacement("1500")
        test.click("save")
        test.waitForGone("screen_Sweldo")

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
        compose.onNodeWithText("Calendar").performClick()
        test.press("day_${today.toEpochDay()}")
        test.waitFor("picked_day")
        test.waitFor("due_1_${today.toEpochDay()}")
        test.waitForGone("total_before")

        test.press("day_${today.toEpochDay()}")
        test.waitForGone("picked_day")
        test.waitFor("total_before")
    }

    @Test
    fun aBillIsSetAsideForPaidAndTakenBackFromTheCalendar() {
        val today = LocalDate.now()
        val cash = test.id("Cash")
        val bills = test.id("Bills")
        test.read {
            val water = PlannedRow(
                name = "Water",
                amount = 500_00,
                firstDue = today.toEpochDay(),
                repeats = Repeat.ONCE.code,
                accountId = cash,
                categoryId = bills,
            )
            test.app.store.savePlanned(water)
        }
        compose.onNodeWithText("Calendar").performClick()
        val row = "due_1_${today.toEpochDay()}"
        test.press(row)
        test.click("bill_set_aside")
        test.waitFor("screen_BillMoney")
        test.click("save")
        test.waitForGone("screen_BillMoney")
        assertEquals(500_00L, test.book().plans.billMoney.single().amount)

        // Paid, it stays in the calendar, and a tap says that it was not.
        test.press(row)
        test.waitFor("screen_Money")
        test.click("save")
        test.waitForGone("screen_Money")
        val paid = added().single().transaction.id
        test.press("settled_$paid")
        test.waitFor("screen_Paid")
        test.click("save")
        compose.waitUntil(10_000) { added().isEmpty() }
        test.waitFor(row)

        test.click("undo")
        compose.waitUntil(10_000) { added().size == 1 }
        test.waitFor("settled_$paid")
    }

    @Test
    fun anInstallmentWithoutACardIsAddedInLoans() {
        compose.onNodeWithText("Plan").performClick()
        test.press("section_LOANS")
        test.press("add_installment")
        test.waitFor("screen_Entry")
        test.field("way_IN_PERSON").performClick()
        test.waitFor("screen_Planned")
        test.field("planned_name").performTextInput("Phone")
        test.field("planned_amount").performTextInput("1500")
        test.field("planned_payments").performTextInput("12")
        test.field("planned_paid").performTextInput("4")
        test.field("category_${test.id("Shopping")}").performClick()
        test.field("account_${test.id("Cash")}").performClick()
        test.click("save")
        test.waitForGone("screen_Planned")

        test.waitFor("direct_1")
        test.node("direct_1").assertTextContains("4 of 12 paid", substring = true)
    }

    private fun rent(due: LocalDate = LocalDate.now().plusDays(3)): Long {
        val cash = test.id("Cash")
        val bills = test.id("Bills")
        return test.read {
            test.app.store.savePlanned(
                PlannedRow(
                    name = "Rent",
                    amount = 8_000_00,
                    firstDue = due.toEpochDay(),
                    repeats = Repeat.MONTHLY.code,
                    accountId = cash,
                    categoryId = bills,
                ),
            )
        }
    }

    @Test
    fun aBillPaidInAdvanceIsClosedWithoutMoneyAndCanBeDueAgain() {
        val due = LocalDate.now().plusDays(3)
        val bill = rent(due)
        compose.onNodeWithText("Plan").performClick()
        // There is not nearly enough in the account, which does not matter.
        test.press("bill_$bill")
        test.waitFor("screen_Money")
        test.click("bill_already")
        test.click("confirm_already")
        test.waitForGone("screen_Money")
        fun next() = test.book().bills(LocalDate.now()).single().next?.date
        assertEquals(due.plusMonths(1), next())
        assertEquals(emptyList<Any>(), added())

        // In the calendar it is paid on the day it was due, and a tap there says that it was not.
        compose.onNodeWithText("Calendar").performClick()
        val row = "already_${bill}_${due.toEpochDay()}"
        test.press(row)
        test.waitFor("screen_Paid")
        test.click("save")
        test.waitForGone("screen_Paid")
        assertEquals(due, next())
        test.waitForGone(row)

        test.click("undo")
        compose.waitUntil(10_000) { next() == due.plusMonths(1) }
        test.waitFor(row)
    }

    @Test
    fun aNewBillCanBePaidAlreadyForItsClosestDate() {
        compose.onNodeWithText("Plan").performClick()
        test.press("add_bill")
        test.field("planned_name").performTextInput("Internet")
        test.field("planned_amount").performTextInput("1699")
        test.field("account_${test.id("Cash")}").performClick()
        test.field("planned_already").performClick()
        test.click("save")
        test.waitForGone("screen_Planned")

        val book = test.book()
        assertEquals(1, book.alreadyPaid().size)
        assertEquals(book.alreadyPaid().single().date.plusMonths(1), book.bills(LocalDate.now()).single().next?.date)
    }

    @Test
    fun whereReadyMoneyIsKeptIsShownAndNotAsked() {
        val bill = rent()
        compose.onNodeWithText("Plan").performClick()
        test.press("bill_$bill")
        test.click("bill_set_aside")
        test.waitFor("screen_BillMoney")
        test.field("bill_account").assertTextContains("Cash", substring = true)
        test.node("account_${test.id("Cash")}").assertDoesNotExist()
        test.field("from_none")
    }

    @Test
    fun eachWayToPayAnInstallmentOffersOnlyItsOwnAccounts() {
        val cash = test.id("Cash")
        val bank = test.id("BDO")
        val visa = test.id("Visa")
        compose.onNodeWithText("Plan").performClick()
        test.press("section_LOANS")
        test.press("add_installment")
        // There is a card, so that is what it starts with.
        test.waitFor("screen_Entry")
        test.node("way_CREDIT_CARD").assertIsSelected()
        test.field("account_$visa")
        test.node("account_$cash").assertDoesNotExist()

        test.field("way_DEBIT_CARD").performClick()
        test.waitFor("screen_Planned")
        test.field("account_$bank")
        test.node("account_$cash").assertDoesNotExist()

        test.field("way_IN_PERSON").performClick()
        test.field("account_$cash")
        test.node("account_$visa").assertDoesNotExist()

        test.field("way_PAY_LATER").performClick()
        test.waitFor("screen_Entry")
        test.waitForGone("account_$visa")
    }
}
