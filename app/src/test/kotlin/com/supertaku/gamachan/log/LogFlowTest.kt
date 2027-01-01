package com.supertaku.gamachan.log

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.data.setBudget
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.Event
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** From the log bar to what is saved. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class LogFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }

    @Before
    fun setUp() = test.setUp()

    /** Entries after the three opening balances of setup. */
    private fun added() = test.book().entries.drop(3)

    private fun type(text: String) {
        test.openBar()
        test.node("log_bar").performTextInput(text)
    }

    /** Sends a line that has something to ask. */
    private fun send(text: String) {
        type(text)
        test.click("log_send")
        test.waitFor("screen_Confirm")
    }

    private fun said(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    /** The account picked on the card. */
    private fun picked(tag: String, account: String) = test.node("card_0_${tag}_${test.id(account)}").assertIsSelected()

    private fun value(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)

    private fun back() {
        // Whatever takes Back must be on screen first.
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    }

    private fun barText(text: String) = test.node("log_bar").assertTextContains(text)

    @Test
    fun theButtonOpensTheBarOnEveryTabWithTheFullFormOneTapAway() {
        for (name in listOf("Accounts", "Plan", "Calendar", "Home")) {
            compose.onNodeWithText(name).performClick()
            test.node("log_bar").assertDoesNotExist()
            test.click("add_entry")
            test.waitFor("log_bar")
            test.node("log_bar").assertIsDisplayed()
            // The same button closes it.
            test.click("add_entry")
            test.waitForGone("log_bar")
        }
        test.openForm()
        test.waitFor("screen_Entry")
    }

    @Test
    fun aClearLineIsSavedAtOnceAndSaidBack() {
        save("- 80 coffee Food Cash")

        said("Saved ₱80, Coffee, from Cash. Budget: None.")
        val saved = added().single()
        assertEquals("coffee", saved.note)
        assertEquals(LocalDate.now(), saved.transaction.date)
        val event = saved.transaction.event as Event.Expense
        assertEquals(listOf(80_00L, test.id("Food"), test.id("Cash")), listOf(event.amount, event.category.id, event.from.id))
        // The bar is closed, and empty for the next one.
        test.node("log_bar").assertDoesNotExist()
        test.openBar()
        test.node("log_send").assertIsNotEnabled()
    }

    @Test
    fun moreThanIsSafeToSpendAsksForTheBalanceAndIsUndoneWithIt() {
        type("- 700 party Food Cash")
        test.click("log_send")
        test.waitFor("over_safe")
        test.node("over_safe").assertTextContains("₱700 is ₱500 more than your safe to spend.")
        val box = "real_balance_${test.id("Cash")}"
        // The box starts empty, and there is no way around it.
        test.node("save").assertIsNotEnabled()
        assertEquals(emptyList<Any>(), added())

        // Closed, what was typed is still there, and nothing is saved.
        test.click("close")
        test.waitFor("screen_Confirm")
        assertEquals(emptyList<Any>(), added())
        test.click("save")
        test.field(box).performTextInput("450")
        test.node("save").assertIsEnabled()
        test.click("save")
        test.waitForGone("screen_Overspending")

        assertEquals(2, added().size)
        val cash = test.book().accounts.first { it.name == "Cash" }
        assertEquals(450_00L, test.book().balance(cash))
        test.click("undo")
        compose.waitUntil(10_000) { added().isEmpty() }
        // The bar is empty again: it was saved.
        test.openBar()
        test.node("log_send").assertIsNotEnabled()
    }

    @Test
    fun whatIsMissingIsChosenBeforeSaveWorks() {
        send("80 zzz")
        compose.onNodeWithText("Still needed: account").assertIsDisplayed()
        test.node("save").assertIsNotEnabled()
        // Without a category it is spending in no budget, which is fine.
        test.field("card_0_category_none")

        test.field("card_0_account_${test.id("Cash")}").performClick()
        test.node("save").assertIsEnabled()
        test.click("save")
        test.waitForGone("screen_Confirm")

        val event = added().single().transaction.event as Event.Expense
        assertEquals("None", test.book().accounts.first { it.id == event.category.id }.name)
    }

    @Test
    fun theSecondTimeTheAccountIsKnown() {
        save("coffee 80 Cash")
        save("coffee 95")

        assertEquals(2, added().size)
        assertEquals(test.id("Cash"), (added().last().transaction.event as Event.Expense).from.id)
    }

    @Test
    fun aBudgetAndAnAccountAreOfferedWhileTyping() {
        test.read { test.app.store.setBudget(test.id("Food"), 3_000_00, eachPayday = false, name = "") }
        type("- 200 Jollibee Fo")
        test.waitFor("offer_name_Food")
        compose.onNodeWithText("₱3,000 left").assertExists()

        test.click("offer_name_Food")
        barText("- 200 Jollibee Food ")
        // The account is what is still to come.
        test.node("offer_name_Food").assertDoesNotExist()
        test.click("offer_name_Cash")
        barText("- 200 Jollibee Food Cash ")

        test.click("log_send")
        said("Saved ₱200, Jollibee, from Cash. Food has ₱2,800 left.")
    }

    @Test
    fun aSwipePutsTheMessageAwayAndKeepsTheEntry() {
        save("coffee 80 Cash")
        test.node("snack").performTouchInput { swipeLeft() }

        test.waitForGone("snack")
        assertEquals(1, added().size)
    }

    @Test
    fun aLineThatMayPayABillIsAskedAbout() {
        test.read {
            val bills = test.id("Bills")
            test.app.store.savePlanned(PlannedRow(
                    name = "Internet",
                    amount = 1_699_00,
                    categoryId = bills,
                    accountId = test.id("Cash"),
                    firstDue = LocalDate.now().toEpochDay(),
                    repeats = "monthly",
                ))
        }
        send("- 1699 internet Bills Cash")
        test.waitFor("offer_0_0")
        assertEquals(emptyList<Any>(), added())
    }

    @Test
    fun severalEntriesAreShownAndSavedTogether() {
        send("food 80 Cash\nfood 0 Cash; lent Ben 500 Cash")
        compose.onNodeWithText("Check these 3 entries").assertIsDisplayed()

        test.click("save")
        test.waitFor("message")
        compose.onNodeWithText("Entry 2: The amount must be more than zero").assertIsDisplayed()
        assertEquals(emptyList<Any>(), added())

        test.field("remove_1").performClick()
        // The refusal was about a card that is gone.
        test.node("message").assertDoesNotExist()
        test.click("save")
        test.waitForGone("screen_Confirm")
        assertEquals(2, added().size)
    }

    @Test
    fun aCardPaymentIsSavedAsOne() {
        save("bayad Visa 200 galing BDO")
        said("Moved ₱200 from BDO to Visa.")

        val event = added().single().transaction.event as Event.CardPayment
        assertEquals(200_00L, event.amount)
        val visa = test.book().accounts.first { it.name == "Visa" }
        assertEquals(-100_00L, test.book().ledger.balance(Account(visa.id, visa.kind)))
    }

    @Test
    fun whatHappenedCanBeChangedOnTheCard() {
        // Two numbers, so it is asked which is the amount.
        send("+ 200 7 Jollibee Food Cash")
        test.field("pick_0").performClick()
        compose.onNodeWithText("You received").assertIsDisplayed()

        test.click("card_0_type")
        test.click("card_0_type_EXPENSE")
        compose.onNodeWithText("You spent").assertIsDisplayed()

        test.click("save")
        test.waitForGone("screen_Confirm")
        assertEquals(200_00L, (added().single().transaction.event as Event.Expense).amount)
    }

    @Test
    fun aCardPurchaseAsksHowManyPayments() {
        send("12000 15 phone Shopping Visa")
        test.field("pick_0").performClick()
        test.field("payments_1").assertIsSelected()

        test.field("payments_3").performClick()
        test.field("monthly").performTextInput("4200")
        test.field("total").assertTextEquals("₱12,600 in all, ₱600 of it fees")
        test.click("save")
        test.waitForGone("screen_Confirm")

        val event = added().single().transaction.event as Event.InstallmentPurchase
        assertEquals(12_600_00L to 3, event.total to event.months)
    }

    @Test
    fun aLoanWithNoClearDirectionIsNotSavedUntilItIsChosen() {
        send("utang kay Ben 200 Cash")
        // Its card is already open, as something is missing.
        test.field("new_person").assertTextContains("Ben")
        test.node("save").assertIsNotEnabled()

        test.field("loan_BORROW").performClick()
        test.click("save")
        test.waitForGone("screen_Confirm")

        assertEquals(200_00L, (added().single().transaction.event as Event.Borrow).amount)
    }

    @Test
    fun closingTheCardAsksFirst() {
        send("coffee 80 zzz lent Ben")

        back()
        test.click("keep")
        test.waitFor("screen_Confirm")

        test.press("close")
        test.click("discard")
        test.waitForGone("screen_Confirm")
        test.openBar()
        test.node("log_send").assertIsNotEnabled()
        assertEquals(emptyList<Any>(), added())
    }

    @Test
    fun backClosesTheBarAndLeavingWithSomethingInItAsksFirst() {
        test.openBar()
        test.node("log_bar").performTextInput("coffee 80")

        back()
        test.waitForGone("log_bar")
        back()
        test.click("keep")
        test.openBar()
        barText("coffee 80")

        back()
        test.waitForGone("log_bar")
        back()
        test.click("discard")
        test.openBar()
        test.node("log_send").assertIsNotEnabled()
    }

    @Test
    fun theFullFormAsksOnlyIfSomethingWasChanged() {
        test.openForm()
        back()
        test.waitForGone("screen_Entry")

        test.openForm()
        test.field("amount").performTextInput("80")
        test.press("close")
        test.waitFor("discard")
        test.click("discard")
        test.waitForGone("screen_Entry")
        assertEquals(emptyList<Any>(), added())
    }

    @Test
    fun theBarSurvivesRotation() {
        test.openBar()
        test.node("log_bar").performTextInput("coffee 80")

        compose.activityRule.scenario.recreate()

        test.waitFor("safe_to_spend")
        test.openBar()
        barText("coffee 80")
    }

    @Test
    fun theCardSurvivesRotation() {
        send("80 zzz")
        test.click("change_0")
        test.field("account_${test.id("Cash")}").performClick()

        compose.activityRule.scenario.recreate()

        test.waitFor("screen_Confirm")
        test.field("amount").assertTextContains("80")
        test.field("done_0").performClick()
        picked("account", "Cash")
        assertEquals(emptyList<Any>(), added())
    }

    /** Sends a line that is clear. */
    private fun save(text: String) {
        type(text)
        test.click("log_send")
        test.waitFor("snack")
        assertFalse(test.shown("screen_Confirm"))
    }

    /** The words highlighted in the bar itself. */
    private fun highlighted(): List<String> {
        val text = test.node("log_bar").fetchSemanticsNode().config[SemanticsProperties.EditableText]
        return text.spanStyles.map { text.text.substring(it.start, it.end) }
    }

    @Test
    fun theWordsUnderstoodAreHighlightedAndShownAsButtons() {
        test.openBar()
        test.node("log_bar").performTextInput("bayad lunch 150 Visa")
        test.waitFor("word_2")

        assertEquals(listOf("bayad", "150", "Visa"), highlighted())
        test.node("word_0").assertTextEquals("bayad · type").assertIsSelected()
        test.node("word_1").assertTextEquals("150 · amount")
        test.node("word_2").assertTextEquals("Visa · account")
    }

    @Test
    fun aTappedWordIsPlainTextUntilTappedAgain() {
        test.openBar()
        test.node("log_bar").performTextInput("bayad lunch 150 Visa")
        test.waitFor("word_2")

        test.field("word_0").performClick()
        test.node("word_0").assertTextEquals("bayad · text").assertIsNotSelected()
        assertEquals(listOf("150", "Visa"), highlighted())
        test.field("word_0").performClick()
        test.node("word_0").assertTextEquals("bayad · type")
        test.field("word_0").performClick()

        test.click("log_send")
        test.waitFor("snack")
        assertEquals("bayad lunch", added().single().note)
    }

    @Test
    fun usualEntriesShowOnlyInTheEmptyBarAndOpenTheCard() {
        repeat(3) { save("kape 50 Cash") }
        test.node("usual_0").assertDoesNotExist()

        test.openBar()

        test.waitFor("usual_0")
        test.node("usual_0").assertContentDescriptionEquals("Kape ₱50, Cash")
        test.node("usual_1").assertDoesNotExist()

        test.click("usual_0")
        test.waitFor("screen_Confirm")
        value("card_0_amount").assertTextEquals("₱50")
        // Nothing is saved without the card, and closing it untouched has nothing to ask.
        assertEquals(3, added().size)
        test.press("close")
        test.waitForGone("screen_Confirm")
        assertEquals(3, added().size)

        test.openBar()
        test.click("usual_0")
        test.click("save")
        test.waitForGone("screen_Confirm")
        assertEquals(4, added().size)
    }

    @Test
    fun typingPutsTheUsualEntriesAway() {
        repeat(3) { save("kape 50 Cash") }
        test.openBar()
        test.waitFor("usual_0")

        test.node("log_bar").performTextInput("jeep")

        test.node("usual_0").assertDoesNotExist()
    }

    @Test
    fun undoRemovesWhatWasJustSaved() {
        save("coffee 80 Cash; kape 50 Cash")
        test.waitFor("undo")
        said("Saved.")

        test.click("undo")

        compose.waitUntil(10_000) { added().isEmpty() }
        test.node("snack").assertDoesNotExist()
    }

    @Test
    fun aRefusedUndoSaysWhy() {
        save("coffee 80 Cash")
        test.waitFor("undo")
        // Removed behind the screen's back, so there is nothing left to take back.
        test.read { test.app.store.delete(4) }

        test.click("undo")

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("That entry is not saved").fetchSemanticsNodes().isNotEmpty()
        }
        test.node("undo").assertDoesNotExist()
    }

    @Test
    fun undoGoesAwayAfterAFewSeconds() {
        save("coffee 80 Cash")
        test.waitFor("undo")

        compose.mainClock.advanceTimeBy(7_000)

        test.node("snack").assertDoesNotExist()
        assertEquals(1, added().size)
    }

    @Test
    fun undoPutsAnEditedEntryBack() {
        save("coffee 80 Cash")
        test.openTransactions()
        // After the three opening balances of setup.
        test.press("entry_4")
        test.waitFor("screen_Entry")
        // Opening an entry ends the offer to undo saving it.
        test.field("amount").performTextReplacement("95")
        test.click("save")
        test.waitForGone("screen_Entry")
        assertEquals(95_00L, (added().single().transaction.event as Event.Expense).amount)

        test.click("undo")

        compose.waitUntil(10_000) { (added().single().transaction.event as Event.Expense).amount == 80_00L }
    }

    @Test
    fun deletingAsksFirstAndCanBeUndone() {
        save("coffee 80 Cash")
        test.openTransactions()
        // After the three opening balances of setup.
        test.press("entry_4")
        test.waitFor("screen_Entry")

        test.field("delete").performClick()
        test.click("confirm_delete")
        test.waitForGone("screen_Entry")

        compose.waitUntil(10_000) { added().isEmpty() }
        test.click("undo")
        compose.waitUntil(10_000) { added().singleOrNull()?.note == "coffee" }
    }

    @Test
    fun aLoanSavedFromTheBarIsListedOnThePlanTabAndCanBeUndone() {
        send("coffee 80 Cash\nlent Ben 500 Cash")
        test.click("save")
        test.waitForGone("screen_Confirm")
        val ben = test.id("Ben")

        compose.onNodeWithText("Plan").performClick()
        test.press("section_LOANS")
        test.waitFor("loan_row_$ben")

        test.click("undo")
        compose.waitUntil(10_000) { added().isEmpty() }
        test.waitFor("loans_empty")
    }

    @Test
    fun twoTapsOnSaveSaveOnce() {
        type("coffee 80 Cash; kape 50 Cash")

        // Both taps land before anything can be redrawn.
        test.node("log_send").performTouchInput {
            down(center)
            up()
            down(center)
            up()
        }
        test.waitFor("snack")

        assertEquals(2, added().size)
    }
}
