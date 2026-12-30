package com.supertaku.gamachan.accounts

import java.time.LocalDate
import com.supertaku.gamachan.engine.nextDueDate
import com.supertaku.gamachan.ui.shortDay
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// The size of an ordinary phone, so lists show more than a row or two.
@Config(qualifiers = "w411dp-h891dp")
class AccountFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }

    @Before
    fun setUp() {
        test.setUp()
        compose.onNodeWithText("Accounts").performClick()
        test.waitFor("screen_Accounts")
    }

    private fun waitForText(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun showsNetWorthAndWhatACardOwes() {
        test.field("net_worth").assertTextEquals("₱5,700")
        compose.onNodeWithText("Counts all debt in full, installments too.").assertExists()
        waitForText("Owed ₱300")
    }

    @Test
    fun anAccountAddedHereUpdatesTheScreen() {
        test.press("new_account")
        test.field("account_name").performTextInput("GCash")
        test.field("kind_EWALLET").performClick()
        test.field("account_balance").performTextInput("250")

        compose.activityRule.scenario.recreate()

        test.waitFor("screen_Account")
        test.field("account_name").assertTextContains("GCash")
        test.field("account_balance").assertTextContains("250")
        test.click("save")
        test.waitForGone("screen_Account")

        waitForText("₱5,950")
        val wallet = test.book().accounts.last()
        assertEquals(AccountKind.EWALLET, wallet.kind)
        assertEquals(true, wallet.forSpending)
        val opening = test.book().entries.last().transaction.event as Event.OpeningBalance
        assertEquals(wallet.id, opening.account.id)
        assertEquals(250_00L, opening.amount)
    }

    @Test
    fun aNameAlreadyUsedIsRefused() {
        test.press("new_account")
        test.field("account_name").performTextInput("cash")
        test.click("save")

        test.waitFor("message")
        compose.onNodeWithText("Give each account a different name.").assertIsDisplayed()
        test.field("account_name").assertTextContains("cash")
        assertEquals(3, test.book().accounts.count { it.kind.countsInNetWorth })
    }

    @Test
    fun aCardCanBeRenamedAndGivenADueDay() {
        val visa = test.id("Visa")
        test.press("account_row_$visa")
        // Its kind is fixed, and there is nothing to delete.
        test.node("kind_CASH").assertDoesNotExist()
        test.node("delete").assertDoesNotExist()
        test.field("account_name").performTextReplacement("BPI card")
        test.field("due_day").performTextInput("40")
        test.click("save")
        test.waitFor("message")

        test.field("due_day").performTextReplacement("5")
        test.click("save")
        test.waitForGone("screen_Account")

        waitForText("Due " + shortDay(nextDueDate(5, LocalDate.now()), LocalDate.now()))
        compose.onNodeWithText("BPI card", substring = true).performScrollTo().assertIsDisplayed()
        assertEquals(AccountKind.CREDIT_CARD, test.book().accounts.first { it.id == visa }.kind)
    }

    @Test
    fun forSpendingCanBeTurnedOff() {
        val cash = test.id("Cash")
        test.press("account_row_$cash")
        test.field("account_spending").performClick()
        test.click("save")
        test.waitForGone("screen_Account")

        assertEquals(false, test.book().accounts.first { it.id == cash }.forSpending)
    }
}
