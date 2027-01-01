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
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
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
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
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

    /** More than there is, so it is asked about on a card. */
    private val SHORT = "Transfer 6000 BDO Cash"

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

    private fun guide(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasTestTag("log_guide") and hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun back() {
        // Whatever takes Back must be on screen first.
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    }

    private fun barText(text: String) = test.node("log_bar").assertTextContains(text)

    @Test
    fun theButtonOpensTheBarOnEveryTab() {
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
    }

    @Test
    fun aClearLineIsSavedAtOnceAndSaidBack() {
        save("- 80 coffee Food Cash")

        said("Saved ₱80, Coffee, from Cash. Budget: Random.")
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
    fun theSecondTimeTheAccountIsKnown() {
        save("- 80 coffee Cash")
        save("- 95 coffee")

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
        save("- 80 coffee Cash")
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
    fun aCardPaymentIsSavedAsOne() {
        save("Transfer 200 BDO Visa")
        said("Moved ₱200 from BDO to Visa.")

        val event = added().single().transaction.event as Event.CardPayment
        assertEquals(200_00L, event.amount)
        val visa = test.book().accounts.first { it.name == "Visa" }
        assertEquals(-100_00L, test.book().ledger.balance(Account(visa.id, visa.kind)))
    }

    @Test
    fun closingTheCardAsksFirst() {
        send(SHORT)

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
        test.node("log_bar").performTextInput("- 80 coffee")

        back()
        test.waitForGone("log_bar")
        back()
        test.click("keep")
        test.openBar()
        barText("- 80 coffee")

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
        test.node("log_bar").performTextInput("- 80 coffee")

        compose.activityRule.scenario.recreate()

        test.waitFor("safe_to_spend")
        test.openBar()
        barText("- 80 coffee")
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
        test.node("log_bar").performTextInput("- 150 lunch Visa")
        test.waitFor("word_2")

        assertEquals(listOf("-", "150", "Visa"), highlighted())
        test.node("word_0").assertTextEquals("- · type").assertIsSelected()
        test.node("word_1").assertTextEquals("150 · amount")
        test.node("word_2").assertTextEquals("Visa · account")
    }

    @Test
    fun aTappedWordIsPlainTextUntilTappedAgain() {
        test.openBar()
        test.node("log_bar").performTextInput("- 150 food lunch Visa")
        test.waitFor("word_3")

        test.field("word_2").performClick()
        test.node("word_2").assertTextEquals("food · text").assertIsNotSelected()
        assertEquals(listOf("-", "150", "Visa"), highlighted())
        test.field("word_2").performClick()
        test.node("word_2").assertTextEquals("food · category")
        test.field("word_2").performClick()

        test.click("log_send")
        test.waitFor("snack")
        assertEquals("food lunch", added().single().note)
    }

    @Test
    fun aUsualEntryIsTypedForYouFromTheEmptyBar() {
        repeat(3) { save("- 50 kape Cash") }
        test.openBar()
        test.waitFor("usual_0")
        test.node("usual_0").assertContentDescriptionEquals("Kape ₱50, Cash")
        test.node("usual_1").assertDoesNotExist()

        test.click("usual_0")
        barText("- 50 kape Cash ")
        guide("Ready to save")
        assertEquals(3, added().size)
        test.click("log_send")
        test.waitFor("snack")
        assertEquals(4, added().size)
    }

    @Test
    fun typingPutsTheUsualEntriesAway() {
        repeat(3) { save("- 50 kape Cash") }
        test.openBar()
        test.waitFor("usual_0")

        test.node("log_bar").performTextInput("- ")

        test.node("usual_0").assertDoesNotExist()
    }

    @Test
    fun undoRemovesWhatWasJustSaved() {
        save("- 80 coffee Cash; - 50 kape Cash")
        test.waitFor("undo")
        said("Saved.")

        test.click("undo")

        compose.waitUntil(10_000) { added().isEmpty() }
        test.node("snack").assertDoesNotExist()
    }

    @Test
    fun aRefusedUndoSaysWhy() {
        save("- 80 coffee Cash")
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
        save("- 80 coffee Cash")
        test.waitFor("undo")

        compose.mainClock.advanceTimeBy(7_000)

        test.node("snack").assertDoesNotExist()
        assertEquals(1, added().size)
    }

    @Test
    fun undoPutsAnEditedEntryBack() {
        save("- 80 coffee Cash")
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
        save("- 80 coffee Cash")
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
    fun twoTapsOnSaveSaveOnce() {
        type("- 80 coffee Cash; - 50 kape Cash")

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

    @Test
    fun theBarAsksForOnePartAfterTheOther() {
        test.read { test.app.store.setBudget(test.id("Food"), 3_000_00, eachPayday = false, name = "") }
        test.openBar()
        guide("Start with one of these")
        test.node("log_place").assertDoesNotExist()
        test.click("start_-")
        guide("Put an amount")
        test.node("log_place").assertTextEquals("1 of 4")
        test.node("log_bar").performTextInput("200 ")
        guide("What is it?")
        test.node("log_bar").performTextInput("Jollibee ")
        guide("Which budget? Or leave it: Random")
        test.click("offer_name_Food")
        guide("Which account?")
        test.node("log_place").assertTextEquals("4 of 4")
        test.click("offer_name_Cash")
        guide("Ready to save")
        test.node("log_place").assertDoesNotExist()
    }

    @Test
    fun whatIsMissingIsAskedInTheBar() {
        type("- 80 zzz")
        test.click("log_send")
        guide("Which account? Pick one")
        barText("- 80 zzz")
        test.node("screen_Confirm").assertDoesNotExist()
        assertEquals(emptyList<Any>(), added())

        test.click("offer_name_Cash")
        barText("- 80 zzz Cash ")
        test.click("log_send")
        said("Saved ₱80, Zzz, from Cash. Budget: Random.")
        // The next time it is known, and that is said.
        type("- 90 zzz")
        test.click("log_send")
        said("Saved ₱90, Zzz, from Cash, as usual. Budget: Random.")
    }

    @Test
    fun aLineWithoutAStartKeepsItsWords() {
        type("200 Jollibee Cash")
        guide("Start with -, + or Transfer")
        test.click("start_-")
        barText("- 200 Jollibee Cash ")
        guide("Ready to save")
    }

    @Test
    fun spacesAfterTheCursorDoNotHideWhatComesNext() {
        type("Transfer 500   ")
        test.node("log_bar").performTextInputSelection(TextRange(13))
        test.waitFor("offer_name_BDO")
        test.node("log_bar").performTextInputSelection(TextRange(8))
        test.node("offer_name_BDO").assertDoesNotExist()
    }

    @Test
    fun loansAreAddedInPlan() {
        type("lent Ben 500")
        guide("Loans are added in Plan. Tap New loan.")
        test.click("log_send")
        guide("Loans are added in Plan. Tap New loan.")
        test.click("start_loan")
        test.waitFor("screen_Entry")
        test.field("loan_LEND")
    }

    @Test
    fun whichOfSeveralEntriesIsMissingSomethingIsSaid() {
        type("- 80 food Cash; - 0 food Cash")
        test.click("log_send")
        guide("Entry 2: How much? Put an amount after -")
        assertEquals(emptyList<Any>(), added())
    }

    @Test
    fun severalEntriesAreShownAndSavedTogether() {
        send("$SHORT; - 80 food Cash; - 50 kape Cash")
        compose.onNodeWithText("Check these 3 entries").assertIsDisplayed()
        test.field("remove_0").performClick()
        test.click("save")
        test.waitForGone("screen_Confirm")
        assertEquals(2, added().size)
    }

    @Test
    fun whatHappenedCanBeChangedOnTheCard() {
        send("$SHORT; + 200 Jollibee Cash")
        test.field("remove_0").performClick()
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
        send("$SHORT; - 150 phone Shopping Visa")
        test.field("remove_0").performClick()
        test.field("change_0").performClick()
        test.field("payments_1").assertIsSelected()

        test.field("payments_3").performClick()
        test.field("monthly").performTextInput("52")
        test.field("total").assertTextEquals("₱156 in all, ₱6 of it fees")
        test.click("save")
        test.waitForGone("screen_Confirm")

        val event = added().single().transaction.event as Event.InstallmentPurchase
        assertEquals(156_00L to 3, event.total to event.months)
    }

    @Test
    fun theCardSurvivesRotation() {
        send(SHORT)
        test.click("change_0")
        test.field("amount").performTextReplacement("70")

        compose.activityRule.scenario.recreate()

        test.waitFor("screen_Confirm")
        test.field("amount").assertTextContains("70")
        assertEquals(emptyList<Any>(), added())
    }

    @Test
    fun aTransferThatNeedsItsAccountsOffersThem() {
        type("Transfer 500")
        test.click("log_send")
        guide("Which accounts? Pick where it is from")
        test.click("offer_name_BDO")
        guide("To which account?")
        test.click("offer_name_Cash")
        test.click("log_send")
        said("Moved ₱500 from BDO to Cash.")
    }
}
