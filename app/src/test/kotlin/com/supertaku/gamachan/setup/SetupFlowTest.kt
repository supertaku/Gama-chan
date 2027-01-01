package com.supertaku.gamachan.setup

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.engine.PaySchedule
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The welcome, the steps in Help, and the app before there is anything in it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class SetupFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }

    private fun begin() {
        test.waitFor("start_greeting")
        test.click("start_set_up")
        test.waitForGone("start_greeting")
        test.waitFor("start_MONEY")
    }

    private fun says(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun toHelp() {
        begin()
        test.click("start_skip")
        test.waitFor("start_WIDGET")
        test.click("start_next")
        test.waitFor("start_REMINDERS")
        test.click("start_next")
        test.waitFor("start_HELP")
    }

    private fun back() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun heTellsOfTheMoneyBitByBit() {
        begin()
        assertFalse(test.shown("start_back"))
        listOf("goes into one of your accounts", "I keep money apart", "What is left is safe to spend", "Bought something?", "Spent less?")
            .forEach {
                says(it)
                assertTrue(test.shown("start_MONEY"))
                test.click("start_next")
            }
        test.waitFor("start_WIDGET")
        // Back goes the same way, also with the phone's own.
        test.click("start_back")
        test.waitFor("start_MONEY")
        says("Spent less?")
        back()
        says("Bought something?")
        compose.activityRule.scenario.recreate()
        test.waitFor("start_MONEY")
        says("Bought something?")
    }

    @Test
    fun theWelcomeEndsWithTheStepsInHelp() {
        toHelp()
        assertFalse(test.book().settings.setupFinished)
        test.click("start_steps")
        test.waitFor("screen_Guide")
        test.click("close")
        test.waitFor("screen_Home")
        val book = test.book()
        assertTrue(book.settings.setupFinished)
        assertEquals(listOf("Savings"), book.plans.goals.map { it.name })

        // Home offers the steps until that is no longer wanted.
        test.press("steps_go")
        test.waitFor("screen_Guide")
        test.click("close")
        test.press("steps_no")
        test.waitForGone("setup_steps")
        compose.activityRule.scenario.recreate()
        test.waitFor("screen_Home")
        assertFalse(test.shown("setup_steps"))
        // There is no account yet to pick for Savings.
        assertFalse(test.shown("no_account"))
    }

    @Test
    fun theStepsWorkInTheirOrderOnANewPhone() {
        toHelp()
        test.click("start_home")
        test.waitFor("screen_Home")

        // Payday first, which there is no account for yet.
        test.press("settings")
        test.field("settings_payday").performClick()
        test.waitFor("screen_PaySetting")
        test.field("pay_WEEKLY").performClick()
        test.field("weekday_MONDAY").performClick()
        test.field("usual_pay").performTextInput("18000")
        test.field("pay_no_account")
        test.click("save")
        test.waitForGone("screen_PaySetting")
        compose.waitUntil(10_000) { test.book().settings.usualPay == 18_000_00L }
        assertEquals(PaySchedule.Weekly(DayOfWeek.MONDAY), test.book().settings.paySchedule)
        test.click("close")

        // The salary goes into the first account, and savings into the first that is kept out of spending.
        compose.onNodeWithText("Accounts").performClick()
        addAccount("GCash", "1,250.50")
        addAccount("Maya", "300", forSpending = false)
        val book = test.book()
        assertEquals(test.id("GCash"), book.settings.payAccountId)
        assertEquals(test.id("Maya"), book.plans.goals.single().accountId)
        assertEquals(1_550_50L, book.ledger.netWorth())
    }

    private fun addAccount(name: String, balance: String, forSpending: Boolean = true) {
        test.press("new_account")
        test.field("account_name").performTextInput(name)
        test.field("kind_EWALLET").performClick()
        test.field("account_balance").performTextInput(balance)
        if (!forSpending) test.field("account_spending").performClick()
        test.click("save")
        test.waitForGone("screen_Account")
        compose.waitUntil(10_000) { test.book().accounts.any { it.name == name } }
    }

    @Test
    fun everythingToRecordAsksForAnAccountFirst() {
        toHelp()
        test.click("start_home")
        test.waitFor("screen_Home")
        test.click("add_entry")
        test.waitFor("screen_Account")
        test.node("message").assertTextContains("Add an account first", substring = true)
        assertFalse(test.shown("log_bar"))
        test.click("close")
        test.waitForGone("screen_Account")

        // Every tab opens with nothing in it.
        compose.onNodeWithText("Accounts").performClick()
        test.waitFor("screen_Accounts")
        compose.onNodeWithText("Calendar").performClick()
        test.waitFor("screen_Calendar")
        compose.onNodeWithText("Plan").performClick()
        test.press("add_bill")
        test.waitFor("screen_Account")
    }

    @Test
    fun helpHasTheStepsAndThePictureOfTheMoney() {
        test.setUp()
        test.press("settings")
        test.field("settings_guide").performClick()
        test.waitFor("screen_Guide")
        // The first step is open, and each of the others opens with a tap.
        test.waitFor("guide_PAYDAY_open")
        assertFalse(test.shown("guide_SAFE_open"))
        test.field("guide_SAFE").performClick()
        test.waitFor("guide_SAFE_open")
        test.field("guide_PAYDAY").performClick()
        test.waitForGone("guide_PAYDAY_open")
        test.click("close")

        // Each step is tried out in the app, so it opens again where the owner was.
        test.waitFor("screen_Settings")
        test.field("settings_guide").performClick()
        test.waitFor("guide_SAFE_open")
        assertFalse(test.shown("guide_PAYDAY_open"))
        test.click("close")

        test.waitFor("screen_Settings")
        test.field("settings_map").performClick()
        test.waitFor("money_map")
        test.click("close")
        test.waitFor("screen_Settings")
    }
}
