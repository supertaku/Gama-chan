package com.supertaku.gamachan.accounts

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.data.addAccount
import com.supertaku.gamachan.data.changeAccount
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.nextDueDate
import com.supertaku.gamachan.ui.shortDay
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        compose.onNodeWithText("Counts all debt in full, card installments too.").assertExists()
        waitForText("Owed ₱300")
    }

    @Test
    fun whatIsLentCountsOnlyAfterATap() {
        // Nobody owes the owner yet, so there is nothing to add.
        assertFalse(test.shown("net_worth_lent"))
        val cash = Account(test.id("Cash"), AccountKind.CASH)
        test.read {
            val ana = test.app.store.addAccount(AccountKind.OWES_ME, "Ana")
            test.app.store.add(LocalDate.now(), Event.Lend(cash, ana, 300_00))
        }
        test.waitFor("net_worth_lent")
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("₱5,400")).fetchSemanticsNodes().isNotEmpty() }
        test.node("net_worth").assertTextEquals("₱5,400")
        // Only the words: the amount shows in the total once it is added.
        test.node("net_worth_lent").assertTextEquals("+ I lent")

        test.press("net_worth_lent")
        compose.waitForIdle()
        test.node("net_worth").assertTextEquals("₱5,700")
        test.press("net_worth_lent")
        compose.waitForIdle()
        test.node("net_worth").assertTextEquals("₱5,400")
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
    fun theTypeOfAnAccountCanBeChanged() {
        val cash = test.id("Cash")
        val before = test.book().let { it.balance(it.accounts.first { row -> row.id == cash }) }
        test.press("account_row_$cash")
        test.waitFor("screen_AccountPage")
        test.click("account_edit")
        test.waitFor("screen_Account")
        test.field("kind_CASH").assertIsSelected()
        test.field("kind_EWALLET").performClick()
        test.field("kind_EWALLET").assertIsSelected()
        test.click("save")
        test.waitForGone("screen_Account")
        val row = test.book().accounts.first { it.id == cash }
        assertEquals(AccountKind.EWALLET, row.kind)
        assertEquals(before, test.book().balance(row))
    }

    @Test
    fun withEntriesMoneyStaysMoneyAndACardACard() {
        val cash = test.book().accounts.first { it.name == "Cash" }
        val money = listOf(AccountKind.CASH, AccountKind.BANK, AccountKind.EWALLET)
        // Nothing but its start is recorded, so it can be anything.
        assertEquals(money + AccountKind.CREDIT_CARD + AccountKind.PAY_LATER, test.book().kindsFor(cash))
        val food = Account(test.id("Food"), AccountKind.EXPENSE)
        test.read { test.app.store.add(LocalDate.now(), Event.Expense(Account(cash.id, cash.kind), food, 50_00)) }
        assertEquals(money, test.book().kindsFor(cash))
        val refused = test.read {
            runCatching { test.app.store.changeAccount(cash.id, "Cash", forSpending = false, dueDay = null, kind = AccountKind.CREDIT_CARD) }
        }
        assertEquals(true, refused.isFailure)
        assertEquals(AccountKind.CASH, test.book().accounts.first { it.id == cash.id }.kind)
    }

    @Test
    fun aTransferFromAnAccountIsOnlyAskedWhereItGoes() {
        val cash = test.id("Cash")
        val bank = test.id("BDO")
        test.press("account_row_$cash")
        test.waitFor("screen_AccountPage")
        test.click("account_move")
        test.waitFor("screen_Entry")
        compose.onNodeWithText("Transfer").assertIsDisplayed()
        for (type in listOf("EXPENSE", "INCOME", "TRANSFER", "LOAN")) test.node("type_$type").assertDoesNotExist()
        test.node("account_$cash").assertDoesNotExist()

        test.field("amount").performTextInput("150")
        test.field("to_$bank").performClick()
        test.click("save")
        test.waitForGone("screen_Entry")
        val moved = test.book().entries.last().transaction.event as Event.Transfer
        assertEquals(listOf(cash, bank, 150_00L), listOf(moved.from.id, moved.to.id, moved.amount))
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
        test.waitFor("screen_AccountPage")
        test.click("account_edit")
        test.field("account_name").performTextReplacement("BPI card")
        test.field("due_day").performTextInput("40")
        test.click("save")
        test.waitFor("message")

        test.field("due_day").performTextReplacement("5")
        test.click("save")
        // Back on its page, and from there to the list.
        test.waitFor("screen_AccountPage")
        test.click("close")
        test.waitForGone("screen_AccountPage")

        waitForText("Due " + shortDay(nextDueDate(5, LocalDate.now()), LocalDate.now()))
        compose.onNodeWithText("BPI card", substring = true).performScrollTo().assertIsDisplayed()
        assertEquals(AccountKind.CREDIT_CARD, test.book().accounts.first { it.id == visa }.kind)
    }

    @Test
    fun forSpendingCanBeTurnedOff() {
        val cash = test.id("Cash")
        test.press("account_row_$cash")
        test.waitFor("screen_AccountPage")
        test.click("account_edit")
        test.field("account_spending").performClick()
        test.click("save")
        test.waitForGone("screen_Account")

        assertEquals(false, test.book().accounts.first { it.id == cash }.forSpending)
    }

    @Test
    fun aBalanceIsFixedFromThePageAndUndoneThere() {
        val cash = test.id("Cash")
        test.press("account_row_$cash")
        test.waitFor("screen_AccountPage")
        test.click("account_fix")
        test.waitFor("screen_FixBalance")
        test.node("real_balance").performTextInput("900")
        test.click("save")
        test.waitForGone("screen_FixBalance")

        test.waitFor("snack")
        val correction = test.book().entries.last().transaction.event as Event.BalanceCorrection
        assertEquals(-100_00L, correction.change)
        test.click("undo")
        compose.waitUntil(10_000) { test.book().entries.size == 3 }
        test.waitFor("screen_AccountPage")
    }

    @Test
    fun stackedCardsAreTappedAndSlidToChangeWhichIsInFront() {
        val cash = test.id("Cash")
        val bdo = test.id("BDO")
        fun order() = test.app.preferences.cardOrder
        test.click("accounts_stacked")
        test.waitFor("account_row_$bdo")

        // One behind comes to the front first, and is opened from there.
        test.press("account_row_$bdo")
        compose.waitUntil(10_000) { order() == listOf(bdo, cash) }
        test.press("account_row_$bdo")
        test.waitFor("screen_AccountPage")
        test.click("close")
        test.waitForGone("screen_AccountPage")

        // A small move only comes back.
        test.field("account_row_$bdo").performTouchInput { swipe(center, center + Offset(40f, 0f)) }
        compose.waitForIdle()
        assertEquals(listOf(bdo, cash), order())
        test.field("account_row_$bdo").performTouchInput { swipe(center, center + Offset(width * 0.5f, 0f)) }
        compose.waitUntil(10_000) { order() == listOf(cash, bdo) }
        test.field("account_row_$cash").performTouchInput { swipe(center, center - Offset(0f, height * 0.8f)) }
        compose.waitUntil(10_000) { order() == listOf(bdo, cash) }

        // The app remembers the layout.
        compose.activityRule.scenario.recreate()
        test.waitFor("accounts_stacked")
        test.node("accounts_stacked").assertIsSelected()
        test.click("accounts_grid")
        assertEquals(false, test.app.preferences.stackedCards)
    }

    @Test
    fun aPurseThatIsDraggedIsNotOpened() {
        val cash = test.id("Cash")
        test.field("account_row_$cash").performTouchInput { swipe(center, center + Offset(120f, 60f)) }
        compose.waitForIdle()
        assertEquals(false, test.shown("screen_AccountPage"))
    }

    @Test
    fun aNewAccountIsBehindTheOthersInTheStack() {
        val rows = test.book().accounts.take(3)
        assertEquals(
            listOf(rows[2], rows[0], rows[1]).map { it.id },
            // One that is gone is left out.
            frontFirst(rows, listOf(999, rows[2].id)).map { it.id },
        )
    }

    @Test
    fun theRestOfItsHistoryIsInTransactions() {
        test.press("account_row_${test.id("BDO")}")
        test.waitFor("account_all")
        test.click("account_all")

        test.waitForGone("screen_AccountPage")
        test.waitFor("filter_account")
        test.node("filter_account").assertTextContains("BDO", substring = true)
    }

    @Test
    fun anAccountWithNothingRecordedIsDeleted() {
        val bdo = test.id("BDO")
        test.press("account_row_$bdo")
        test.waitFor("screen_AccountPage")
        test.click("account_edit")
        test.field("delete").performClick()
        test.click("confirm_delete")
        test.waitForGone("screen_Account")

        test.waitFor("screen_Accounts")
        assertEquals(null, test.book().accounts.find { it.id == bdo })
    }

    @Test
    fun anAccountWithEntriesIsClosedAndOpenedAgain() {
        val cash = test.id("Cash")
        val bdo = test.id("BDO")
        test.read {
            val store = test.app.store
            val account = (store.ledger().transactions.first().event as Event.OpeningBalance).account
            val food = store.accounts().first { it.name == "Food" }.let { Account(it.id, it.kind) }
            store.add(LocalDate.now(), Event.Expense(account, food, 100_00))
        }
        test.press("account_row_$cash")
        test.waitFor("screen_AccountPage")
        test.click("account_edit")
        test.field("close_account").performClick()
        // What is left in it has to go somewhere.
        test.field("close_to_$bdo").performClick()
        test.click("confirm_close")
        test.waitForGone("screen_Account")

        test.waitForGone("account_row_$cash")
        assertEquals(true, test.book().accounts.first { it.id == cash }.hidden)
        test.press("closed_$cash")
        test.click("reopen_account")
        compose.waitUntil(10_000) { !test.book().accounts.first { it.id == cash }.hidden }
    }
}
