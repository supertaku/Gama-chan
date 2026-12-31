package com.supertaku.gamachan.setup

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.widget.Asked
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The setup, step by step, on real screens. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class SetupFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }
    private val step get() = test.book().settings.setupStep

    /** Goes past the demo of a step, if it has not made way by itself yet. */
    private fun pastDemo(to: String) {
        compose.waitUntil(10_000) { test.shown("start_go") || test.shown(to) }
        if (test.shown("start_go")) test.click("start_go")
        test.waitFor(to)
    }

    private fun begin() {
        test.waitFor("start_greeting")
        test.click("start_set_up")
        test.waitForGone("start_greeting")
        pastDemo("screen_FirstPay")
    }

    /** Payday comes first, and is as good as it is. */
    private fun toAccounts() {
        begin()
        test.field("pay_into").performTextInput("Cash")
        test.click("pay_next")
        pastDemo("screen_Setup")
    }

    private fun addBill() {
        test.click("add_planned")
        test.waitFor("screen_Planned")
    }

    private fun saveCash() {
        toAccounts()
        test.field("balance_1").performTextInput("1,250.50")
        test.click("finish")
        pastDemo("start_BILLS")
    }

    @Test
    fun paydayAndTheAccountsAreSavedTogether() {
        begin()
        test.field("pay_WEEKLY").performClick()
        test.field("weekday_MONDAY").performClick()
        test.field("usual_pay").performTextInput("18000")
        test.field("pay_into").performTextInput("Cash")
        test.click("pay_next")
        pastDemo("screen_Setup")
        test.field("balance_1").performTextInput("1,250.50")
        test.field("add_account").performClick()
        test.field("name_2").performTextInput("BPI card")
        test.field("type_2_CREDIT_CARD").performClick()
        test.field("balance_2").performTextInput("300")
        assertEquals(emptyList<Any>(), test.book().accounts)

        test.click("finish")

        pastDemo("start_BILLS")
        val book = test.book()
        assertEquals(listOf("Cash", "BPI card"), book.accounts.filter { it.kind.countsInNetWorth }.map { it.name })
        assertEquals(950_50L, book.ledger.netWorth())

        assertEquals(PaySchedule.Weekly(DayOfWeek.MONDAY), book.settings.paySchedule)
        assertEquals(18_000_00L, book.settings.usualPay)
        assertEquals(SetupStep.BILLS.ordinal, step)
    }

    @Test
    fun everyStepCanBeDoneAndNothingIsLeftOver() {
        saveCash()
        addBill()
        test.field("planned_name").performTextInput("Internet")
        test.field("planned_amount").performTextInput("1500")
        test.click("save")

        // It is there now, and another can be added.
        test.waitFor("start_BILLS")
        compose.waitUntil(10_000) { test.book().plans.planned.size == 1 }
        test.waitFor("start_bill_${test.book().plans.planned.single().id}")
        test.click("start_next")

        // What the money typed in comes to: the bill is taken off.
        pastDemo("start_SAFE")
        test.field("sum_left")
        test.field("lesson_budgets")
        test.click("start_next")

        pastDemo("screen_Budget")
        test.click("start_skip")

        pastDemo("start_ENTRY")
        test.click("add_entry")
        test.waitFor("log_bar")
        test.node("log_bar").performTextInput("coffee 80 cash food")
        test.click("log_send")
        // The bill takes all there is, so what is really there is asked with it.
        test.field("real_balance_${test.id("Cash")}").performTextInput("1,170.50")
        test.click("save")
        compose.waitUntil(10_000) { test.book().done.isNotEmpty() }
        assertEquals(1, test.book().done.size)
        test.click("start_next")

        test.waitFor("start_EXTRAS")
        test.click("start_next")
        test.click("start_next")
        test.click("start_done")

        test.waitFor("screen_Home")
        compose.waitUntil(10_000) { step == null }
        test.waitForGone("finish_setup")
        compose.activityRule.scenario.recreate()
        test.waitFor("screen_Home")
        assertFalse(test.shown("screen_Start"))
    }

    @Test
    fun whoeverLeavesHalfwayFindsACardOnHome() {
        saveCash()
        test.click("start_later")

        test.waitFor("finish_setup")
        test.press("finish_go")
        // Where it was left, and not from the start.
        pastDemo("start_BILLS")
        test.click("start_later")
        test.waitFor("finish_setup")
        test.press("finish_no")
        test.waitForGone("finish_setup")
        assertEquals(null, step)
    }

    @Test
    fun goingBackAsksWhenSomethingWouldBeLost() {
        saveCash()
        addBill()
        test.field("planned_name").performTextInput("Internet")

        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        test.click("keep")
        test.field("planned_name").assertTextContains("Internet")
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        test.click("discard")

        test.waitFor("start_BILLS")
        assertEquals(emptyList<Any>(), test.book().plans.planned)
    }

    @Test
    fun theArrowGoesBackStepByStep() {
        test.waitFor("start_greeting")
        test.click("start_set_up")
        test.waitForGone("start_greeting")
        assertFalse(test.shown("start_back"))
        pastDemo("screen_FirstPay")
        test.field("usual_pay").performTextInput("18000")
        // Pay has to go somewhere.
        test.click("pay_next")
        compose.onNodeWithText("Type the account your salary goes into.").assertIsDisplayed()
        test.field("pay_into").performTextInput("Cash")
        test.click("pay_next")
        pastDemo("screen_Setup")
        // Nothing is saved yet, and what was typed is still there.
        test.click("start_back")
        test.waitFor("screen_FirstPay")
        test.field("usual_pay").assertTextContains("18000")
        test.click("pay_next")
        pastDemo("screen_Setup")
        test.click("finish")
        pastDemo("start_BILLS")

        test.click("start_back")
        test.waitFor("start_ACCOUNTS")
        test.click("start_back")
        test.waitFor("screen_PaySetting")
        assertFalse(test.shown("start_back"))
        // What was saved is still there on the way forward.
        test.click("save")
        test.waitFor("start_ACCOUNTS")
    }

    @Test
    fun theDemoStaysUntilTheOwnerGoesOn() {
        saveCash()
        test.click("start_show")
        test.waitFor("start_demo")
        compose.mainClock.advanceTimeBy(30_000)
        assertTrue(test.shown("start_demo"))
    }

    @Test
    fun theDemoPlaysAgainOverWhatIsTyped() {
        begin()
        test.field("pay_WEEKLY").performClick()
        test.click("start_show")
        test.waitFor("start_demo")
        pastDemo("screen_FirstPay")
        test.field("pay_WEEKLY").assertIsSelected()
    }

    @Test
    fun fromSettingsItShowsWhatIsThere() {
        test.setUp()
        assertFalse(test.shown("finish_setup"))
        test.press("settings")
        test.field("settings_guide").performClick()

        test.waitFor("screen_PaySetting")
        assertFalse(test.shown("start_demo"))
        test.field("pay_MONTHLY").assertIsSelected()
        // It goes on only once the salary has its account.
        test.click("save")
        assertFalse(test.shown("start_ACCOUNTS"))
        test.field("pay_account_${test.id("BDO")}").performClick()
        test.click("save")
        test.waitFor("start_ACCOUNTS")
        test.waitFor("start_account_${test.id("BDO")}")
        test.click("start_later")

        test.waitFor("screen_Settings")
        assertEquals(null, step)
    }

    @Test
    fun whatTheWidgetAskedForGoesBeforeTheSetup() {
        test.setUp()
        compose.runOnUiThread { test.app.setup = Setup(SetupStep.ACCOUNTS, ahead = null) }
        test.waitFor("screen_Start")
        compose.runOnUiThread { test.app.asked = Asked.Open(Form.Settings) }
        test.waitForGone("screen_Start")
        test.waitFor("screen_Settings")
    }

    @Test
    fun whatWasTypedSurvivesRotation() {
        begin()
        // The 15th and the last working day are picked to begin with.
        listOf(15, 31, 25).forEach { test.field("pay_day_$it").performClick() }
        compose.activityRule.scenario.recreate()
        test.field("pay_day_25").assertIsOn()
        test.field("pay_day_15").assertIsOff()
        test.field("pay_into").performTextInput("GCash")
        test.field("pay_type_EWALLET").performClick()
        test.click("pay_next")
        pastDemo("screen_Setup")
        test.field("balance_1").performTextInput("80")
        test.field("spending_1").performClick()
        test.field("add_account").performClick()
        test.field("name_2").performTextInput("Cash")

        compose.activityRule.scenario.recreate()

        test.waitFor("screen_Setup")
        test.field("name_1").assertTextContains("GCash")
        test.field("type_1_EWALLET").assertIsSelected()
        test.field("balance_1").assertTextContains("80")
        test.field("name_2").assertTextContains("Cash")
        assertEquals(emptyList<Any>(), test.book().accounts)
        test.click("finish")

        pastDemo("start_BILLS")
        val wallet = test.book().accounts.first { it.name == "GCash" }
        assertEquals(AccountKind.EWALLET, wallet.kind)
        assertEquals(false, wallet.forSpending)

        assertEquals(PaySchedule.Monthly(setOf(25)), test.book().settings.paySchedule)
    }

    @Test
    fun doesNotFinishWithoutAName() {
        toAccounts()
        // One account is the only thing that cannot be left for later.
        assertTrue(!test.shown("start_later") && !test.shown("start_skip"))

        test.field("add_account").performClick()
        test.click("finish")

        compose.onNodeWithText("Give every account a name.").assertIsDisplayed()
        assertEquals(emptyList<Any>(), test.book().accounts)
    }

    @Test
    fun aSavingsGoalNeedsAnAccountBeforeGoingOn() {
        toAccounts()
        test.field("add_account").performClick()
        test.field("name_2").performTextInput("BDO")
        test.click("finish")
        pastDemo("start_BILLS")
        assertEquals(test.id("Cash"), test.book().settings.payAccountId)
        // It could be either of them, so the owner says which.
        test.click("start_next")
        test.waitFor("start_pick_account")
        val savings = test.book().plans.goals.single()
        assertEquals(null, savings.accountId)
        test.field("start_goal_${savings.id}").performClick()
        test.waitFor("screen_Goal")
        test.field("goal_account_${test.id("BDO")}").performClick()
        test.click("save")
        test.waitFor("start_BILLS")
        compose.waitUntil(10_000) { test.book().plans.goals.single().accountId != null }
        test.click("start_next")
        pastDemo("start_SAFE")
    }

    @Test
    fun aCardAsksForWhatIsOwedAndIsNeverForSpending() {
        toAccounts()
        // A salary cannot go into a card.
        assertFalse(test.shown("type_1_CREDIT_CARD"))
        test.field("add_account").performClick()
        test.field("spending_2").assertIsEnabled()

        test.field("type_2_CREDIT_CARD").performClick()

        assertFalse(test.shown("spending_2"))
        compose.onNodeWithText("Leave out running installments. You can add them later.", substring = true)
            .assertExists()
    }
}
