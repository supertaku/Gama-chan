package com.supertaku.gamachan.home

import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.data.OwnName
import com.supertaku.gamachan.data.changeSchedule
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.goals.startChoices
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Home, its settings, and the Budgets and Goals sections, through the whole app. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class HomeFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }

    /** 1,000 in cash, less 300 on the card and the cushion of 500. */
    @Before
    fun setUp() {
        test.setUp()
        test.waitFor("safe_to_spend")
    }

    // What is on screen follows a moment after what is saved.
    private fun waitForText(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun openSection(name: String) {
        compose.onNodeWithText("Plan").performClick()
        test.press("section_$name")
    }

    @Test
    fun aTapShowsHowSafeToSpendWasWorkedOut() {
        test.node("safe_to_spend").assertContentDescriptionContains("₱200")
        test.node("safe_to_spend").assertTextContains("Learning your usual pace: day 1 of 14")
        test.node("safe_sum").assertDoesNotExist()

        test.press("safe_to_spend")

        test.waitFor("sum_left")
        test.node("sum_money").assertTextContains("₱1,000")
        test.node("sum_cards").assertTextContains("−₱300")
        test.node("sum_cushion").assertTextContains("−₱500")
        test.node("sum_left").assertTextContains("₱200")
        test.node("sum_bills").assertDoesNotExist()

        test.press("safe_to_spend")
        test.waitForGone("safe_sum")
    }

    @Test
    fun theCushionIsChangedFromTheGear() {
        test.press("settings")
        test.field("settings_cushion").performClick()
        test.waitFor("screen_Cushion")
        test.field("cushion").performTextReplacement("600")
        test.click("save")

        // Back in the settings, and from there to Home.
        test.waitFor("screen_Settings")
        waitForText("₱600")
        test.click("close")
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasContentDescription("₱100")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun aCategoryIsAddedAndHidden() {
        test.press("settings")
        test.field("settings_categories").performClick()
        test.waitFor("screen_Categories")
        test.field("add_category").performClick()
        test.field("category_name").performTextInput("Pets")
        test.click("save")
        test.waitFor("screen_Categories")
        val pets = test.id("Pets")

        test.waitFor("category_row_$pets")
        test.field("category_row_$pets").performClick()
        test.field("hide_category").performClick()
        test.waitFor("screen_Categories")

        assertEquals(true, test.book().accounts.first { it.id == pets }.hidden)
    }

    @Test
    fun aCategoryInUseAsksWhereItsEntriesGoBeforeItIsDeleted() {
        val food = test.book().accounts.first { it.name == "Food" }
        val cash = test.book().accounts.first { it.name == "Cash" }
        val coffee = test.read {
            val event = Event.Expense(Account(cash.id, cash.kind), Account(food.id, food.kind), 80_00)
            test.app.store.add(LocalDate.now(), event, "coffee").id
        }
        val other = test.id("Fun")
        test.press("settings")
        test.field("settings_categories").performClick()
        test.waitFor("screen_Categories")
        test.field("category_row_${food.id}").performClick()
        test.waitFor("screen_Category")
        test.field("delete").performClick()
        // Nothing is picked beforehand, so nothing can be deleted by a quick tap.
        test.node("confirm_delete").assertIsNotEnabled()
        test.field("move_to_$other").performClick()
        test.click("confirm_delete")
        test.waitForGone("screen_Category")

        assertEquals(null, test.book().accounts.find { it.id == food.id })
        val moved = test.book().entries.first { it.transaction.id == coffee }.transaction.event as Event.Expense
        assertEquals(other, moved.category.id)
    }

    @Test
    fun feesCanBeCalledSomethingElse() {
        test.press("settings")
        test.field("settings_categories").performClick()
        test.waitFor("screen_Categories")
        test.field("own_FEES").performClick()
        test.field("own_name").performTextReplacement("Bank fees")
        test.click("save")
        test.waitForGone("screen_OwnName")

        assertEquals("Bank fees", test.book().settings.names[OwnName.FEES])
    }

    @Test
    fun aBudgetIsSetAndUndone() {
        val food = test.id("Food")
        openSection("BUDGETS")
        test.press("add_budget")
        test.waitFor("screen_Budget")
        test.field("category_$food").performClick()
        test.field("budget_amount").performTextInput("1000")
        // More than there is to spend, which is said and may stay.
        test.field("budget_room").assertTextContains("With this, your budgets come to ₱800 more than your safe to spend.")
        test.field("budget_amount").performTextReplacement("200")
        test.click("save")

        test.waitFor("budget_1")
        test.node("budget_1").assertTextContains("₱200 left")
        test.node("budget_1").assertTextContains("₱0 spent of ₱200")

        test.click("undo")
        test.waitFor("budgets_empty")
    }

    @Test
    fun aBudgetCanBeMoreThanIsSafeToSpend() {
        openSection("BUDGETS")
        test.press("add_budget")
        test.waitFor("screen_Budget")
        test.field("category_${test.id("Food")}").performClick()
        test.field("budget_amount").performTextInput("1000")
        test.click("save")
        test.waitFor("budget_1")
        test.node("budgets_safe").assertTextContains("Your budgets come to ₱800 more than your ₱200 safe to spend.")
    }

    @Test
    fun moneyIsSetAsideForAGoalAndUndone() {
        openSection("GOALS")
        test.press("add_goal")
        test.waitFor("screen_Goal")
        test.field("goal_name").performTextInput("Laptop")
        test.field("goal_target").performTextInput("10000")
        test.field("goal_account_${test.id("Cash")}").performClick()
        test.click("save")
        test.waitForGone("screen_Goal")
        val goal = test.book().plans.goals.single().id

        test.press("goal_$goal")
        test.waitFor("screen_GoalSheet")
        test.click("save")
        test.waitFor("screen_GoalMoney")
        // From the account it is kept in, which is filled in.
        test.field("goal_amount").performTextInput("150")
        test.field("goal_safe_after")
        test.click("save")
        waitForText("₱150 set aside")
        // Only the goal knows about it: no entry was made.
        assertEquals(3, test.book().entries.size)

        test.click("undo")
        compose.waitUntil(10_000) { test.book().plans.goalMoves.isEmpty() }
    }

    @Test
    fun aGoalStartsOnAPaydayPickedFromTheOnesToCome() {
        openSection("GOALS")
        test.press("add_goal")
        test.field("goal_name").performTextInput("Laptop")
        test.field("goal_target").performTextInput("10000")
        test.field("goal_account_${test.id("BDO")}").performClick()
        test.field("goal_each").performTextInput("500")
        val second = test.book().startChoices(LocalDate.now())[1]
        test.field("goal_starts").performClick()
        test.click("starts_${second.scheduled.toEpochDay()}")
        test.click("save")
        test.waitForGone("screen_Goal")

        val goal = test.book().plans.goals.single()
        assertEquals(second.scheduled.toEpochDay(), goal.since)
        test.waitFor("goal_${goal.id}")
        test.node("goal_${goal.id}").assertTextContains("₱10,000 to go, of ₱10,000\n0 of 20 paydays")
    }

    @Test
    fun aGoalNeedsAPaydayFirstAndSaysSo() {
        test.read { test.app.store.changeSchedule(PaySchedule.Irregular(emptySet())) }
        openSection("GOALS")
        test.press("add_goal")
        test.field("goal_name").performTextInput("Laptop")
        test.field("goal_needs_payday")
        test.node("goal_starts").assertDoesNotExist()

        test.field("goal_add_pay_date").performClick()
        test.waitFor("screen_PayDate")
        test.click("save")
        // Back on the goal, with what was typed, and now there is a payday to start on.
        test.waitFor("screen_Goal")
        test.waitForGone("goal_needs_payday")
        test.field("goal_name").assertTextContains("Laptop")
        test.field("goal_each").performTextInput("500")
        test.field("goal_starts")
    }

    @Test
    fun aBudgetForEachPaydayHasItsOwnCard() {
        val food = test.id("Food")
        openSection("BUDGETS")
        test.press("add_budget")
        test.waitFor("screen_Budget")
        test.field("category_$food").performClick()
        test.field("budget_each_payday").performClick()
        test.field("budget_amount").performTextInput("200")
        test.waitFor("budget_a_month")
        test.field("budget_a_month").assertTextContains("₱400", substring = true)
        test.click("save")

        test.waitFor("budgets_left_payday")
        test.node("budget_$food").assertTextContains("₱200 left")
        test.node("budgets_left").assertDoesNotExist()
    }

    @Test
    fun aBudgetForCertainDaysSaysWhich() {
        openSection("BUDGETS")
        test.press("add_budget")
        test.waitFor("screen_Budget")
        test.field("category_${test.id("Food")}").performClick()
        test.field("budget_days").performClick()
        test.field("budget_from")
        test.field("budget_to")
        test.field("budget_amount").performTextInput("150")
        test.click("save")

        test.waitFor("budgets_left_days")
        test.node("budget_1").assertTextContains("₱150 left")
        val saved = test.book().plans.budgets.single()
        assertEquals(LocalDate.now().toEpochDay() to LocalDate.now().plusDays(6).toEpochDay(), saved.startsOn to saved.endsOn)
    }

    @Test
    fun moneyPaidBackNeedsOnlyTheAmount() {
        val ana = test.read {
            val store = test.app.store
            val cash = store.ledger().transactions.first().event as Event.OpeningBalance
            store.person(AccountKind.OWES_ME, "Ana").also {
                store.add(LocalDate.now(), Event.Lend(cash.account, it, 500_00))
            }
        }
        openSection("LOANS")
        test.press("loan_row_${ana.id}")
        test.waitFor("screen_PersonSheet")
        test.click("save")
        test.waitFor("screen_Money")
        test.node("amount").assertTextContains("500", substring = true)
        test.node("amount").performTextReplacement("200")
        test.click("save")
        test.waitForGone("screen_Money")

        val back = test.book().entries.last().transaction.event as Event.Collect
        assertEquals(200_00L, back.amount)
    }

    @Test
    fun aPersonIsRenamedFromTheirLoan() {
        val ben = test.read {
            val store = test.app.store
            val cash = store.ledger().transactions.first().event as Event.OpeningBalance
            store.person(AccountKind.I_OWE, "Ben").also {
                store.add(LocalDate.now(), Event.Borrow(cash.account, it, 100_00))
            }
        }
        openSection("LOANS")
        test.press("loan_row_${ben.id}")
        test.waitFor("screen_PersonSheet")
        test.click("sheet_edit")
        test.waitFor("screen_Person")
        test.field("person_name").performTextReplacement("Benjie")
        test.click("save")
        test.waitForGone("screen_Person")

        test.waitFor("loan_row_${ben.id}")
        compose.waitUntil(10_000) { test.book().accounts.any { it.name == "Benjie" } }
    }
}
