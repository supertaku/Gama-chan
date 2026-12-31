package com.supertaku.gamachan.entry

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.ViewModelProvider
import com.supertaku.gamachan.AppViewModel
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.data.addAccount
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import java.time.LocalDate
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
class EntryFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }

    @Before
    fun setUp() = test.setUp()

    /** Entries after the three opening balances of setup. */
    private fun added() = test.book().entries.drop(3)

    private fun typeCoffee() {
        test.openForm()
        test.field("amount").performTextInput("80")
        test.field("account_${test.id("Cash")}").performClick()
        test.field("category_${test.id("Food")}").performClick()
        test.field("note").performTextInput("coffee")
    }

    private fun openHistory() {
        compose.onNodeWithText("History").performClick()
        test.waitFor("screen_History")
    }

    @Test
    fun theAddButtonIsOnEveryTab() {
        for (name in listOf("Accounts", "Plan", "History", "Home")) {
            compose.onNodeWithText(name).performClick()
            test.node("add_entry").assertIsDisplayed()
        }
    }

    @Test
    fun anEntryIsAddedFoundChangedAndDeleted() {
        typeCoffee()
        test.click("save")
        test.waitForGone("screen_Entry")

        val saved = added().single()
        assertEquals("coffee", saved.note)
        assertEquals(LocalDate.now(), saved.transaction.date)
        assertEquals(80_00L, (saved.transaction.event as Event.Expense).amount)

        openHistory()
        test.click("search_open")
        test.waitFor("search")
        test.node("search").performTextInput("coff")
        test.waitFor("entry_${saved.transaction.id}")
        // The entry itself: the total of its day reads the same.
        test.node("entry_${saved.transaction.id}").assertTextContains("−₱80")

        test.press("entry_${saved.transaction.id}")
        test.field("amount").assertTextContains("80.00")
        test.field("amount").performTextReplacement("95.50")
        test.click("save")
        test.waitForGone("screen_Entry")

        // Back on History, still searching, with the list already up to date.
        test.node("search").assertTextContains("coff")
        compose.waitUntil(10_000) { countOf("−₱95.50") > 0 }
        assertEquals("coffee", added().single().note)

        test.press("entry_${saved.transaction.id}")
        test.field("delete").performClick()
        test.click("confirm_delete")
        test.waitForGone("screen_Entry")

        assertEquals(emptyList<Any>(), added())
        test.waitForGone("entry_${saved.transaction.id}")
    }

    @Test
    fun aRefusalIsShownAndWhatWasTypedStays() {
        test.openForm()
        test.field("amount").performTextInput("80")
        test.click("save")

        test.waitFor("message")
        compose.onNodeWithText("Choose an account.").assertIsDisplayed()
        test.field("account_${test.id("Cash")}").performClick()
        test.field("category_${test.id("Food")}").performClick()
        test.field("amount").performTextReplacement("0")
        test.click("save")

        compose.waitUntil(10_000) { countOf("The amount must be more than zero") == 1 }
        // The field it is about is marked, until it is typed in again.
        val marked = SemanticsMatcher.keyIsDefined(SemanticsProperties.Error)
        test.field("amount").assertTextContains("0").assert(marked)
        test.field("account_${test.id("Cash")}").assertIsSelected()
        assertEquals(emptyList<Any>(), added())
    }

    @Test
    fun whatWasTypedSurvivesRotation() {
        typeCoffee()

        compose.activityRule.scenario.recreate()

        test.waitFor("screen_Entry")
        test.field("amount").assertTextContains("80")
        test.field("note").assertTextContains("coffee")
        test.field("account_${test.id("Cash")}").assertIsSelected()
        test.field("category_${test.id("Food")}").assertIsSelected()
        assertEquals(emptyList<Any>(), added())
    }

    @Test
    fun twoTapsOnSaveSaveOnce() {
        typeCoffee()

        // Both taps land before anything can be redrawn.
        test.node("save").performTouchInput {
            down(center)
            up()
            down(center)
            up()
        }
        test.waitForGone("screen_Entry")

        assertEquals(1, added().size)
    }

    @Test
    fun saveCalledTwiceSavesOnce() {
        typeCoffee()
        compose.waitForIdle()

        compose.runOnUiThread {
            val model = ViewModelProvider(compose.activity)[AppViewModel::class.java]
            model.save()
            model.save()
        }
        test.waitForGone("screen_Entry")

        assertEquals(1, added().size)
    }

    @Test
    fun aDeleteTheEngineRefusesSaysWhy() {
        val cash = test.book().accounts.first { it.name == "Cash" }
        val borrowed = test.read {
            val store = test.app.store
            val ben = store.addAccount(AccountKind.I_OWE, "Ben")
            val money = Account(cash.id, cash.kind)
            val borrowed = store.add(LocalDate.now(), Event.Borrow(money, ben, 100_00))
            store.add(LocalDate.now(), Event.Repay(money, ben, 100_00))
            borrowed
        }
        openHistory()

        test.press("entry_${borrowed.id}")
        test.waitFor("screen_Entry")
        test.field("delete").performClick()
        test.click("confirm_delete")

        test.waitFor("message")
        compose.onNodeWithText("That would take a loan below zero. Fix the later payment first.").assertIsDisplayed()
        assertEquals(2, added().size)
    }

    @Test
    fun anOpeningBalanceCanBeChanged() {
        // It is no entry of a day, so it is found on the page of its account.
        val cash = test.id("Cash")
        compose.onNodeWithText("Accounts").performClick()
        test.press("account_row_$cash")
        test.field("started_with").performClick()
        test.waitFor("screen_Entry")

        test.node("type_EXPENSE").assertDoesNotExist()
        test.node("note").assertDoesNotExist()
        test.field("amount").performTextReplacement("1,200")
        test.click("save")
        test.waitForGone("screen_Entry")

        assertEquals(1_200_00L, (test.book().entries.first().transaction.event as Event.OpeningBalance).amount)
    }

    @Test
    fun moneyBackIsASwitchInIncome() {
        test.openForm()
        test.field("type_INCOME").performClick()
        test.field("refund").performClick()
        test.field("amount").performTextInput("80")
        test.field("account_${test.id("Cash")}").performClick()
        test.field("category_${test.id("Food")}").performClick()
        test.click("save")
        test.waitForGone("screen_Entry")

        assertEquals(80_00L, (added().single().transaction.event as Event.Refund).amount)
    }

    @Test
    fun aLoanWithSomeoneNewHasItsOwnForm() {
        test.openForm()
        test.field("type_LOAN").performClick()
        test.waitFor("loan_none")
        test.node("save").assertDoesNotExist()

        test.field("loan_new").performClick()
        test.field("loan_LEND").performClick()
        test.field("amount").performTextInput("500")
        test.field("new_person").performTextInput("Ana")
        test.field("account_${test.id("Cash")}").performClick()
        test.click("save")
        test.waitForGone("screen_Entry")

        assertEquals(500_00L, (added().single().transaction.event as Event.Lend).amount)
    }

    @Test
    fun filtersNarrowTheList() {
        // What the accounts started with is on their own pages, not in History.
        val (cash, bdo) = listOf("Cash", "BDO").map { name ->
            val account = test.book().accounts.first { it.name == name }
            val food = test.book().accounts.first { it.name == "Food" }
            test.read {
                val event = Event.Expense(Account(account.id, account.kind), Account(food.id, food.kind), 80_00)
                test.app.store.add(LocalDate.now(), event, "").id
            }
        }
        openHistory()

        test.click("search_open")
        test.click("filter_account")
        test.click("filter_account_${test.id("BDO")}")

        test.waitForGone("entry_$cash")
        test.node("entry_$bdo").assertIsDisplayed()

        test.click("filter_clear")
        test.waitFor("entry_$cash")
    }

    @Test
    fun closingAFormSavesNothing() {
        typeCoffee()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        test.click("discard")

        test.waitForGone("screen_Entry")
        test.node("screen_Home").assertIsDisplayed()
        assertEquals(emptyList<Any>(), added())
        assertEquals(null as Form?, ViewModelProvider(compose.activity)[AppViewModel::class.java].form)
    }

    private fun countOf(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().size
}
