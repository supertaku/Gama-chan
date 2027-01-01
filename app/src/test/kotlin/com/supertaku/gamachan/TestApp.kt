package com.supertaku.gamachan

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.widget.Asked
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** Helpers for tests that drive the whole app. */
class TestApp(private val compose: ComposeTestRule) {
    val app: GamachanApplication get() = ApplicationProvider.getApplicationContext()

    // The database refuses the main thread, which is where a test runs.
    fun <T> read(block: () -> T): T = runBlocking(Dispatchers.IO) { block() }

    fun book(): Book = read { runBlocking { app.store.book.first() } }

    fun id(account: String): Long = book().accounts.first { it.name == account }.id

    /** Skips first-run setup with ₱1,000 in cash, ₱5,000 in BDO and a card that is owed ₱300. */
    fun setUp(since: LocalDate = LocalDate.now()) {
        save(since)
        waitFor("screen_Home")
    }

    /** The same, with no screen of the app open. */
    fun save(since: LocalDate = LocalDate.now()) {
        read {
            app.store.finishSetup(
                listOf(
                    NewAccount("Cash", AccountKind.CASH, 1_000_00, forSpending = true),
                    NewAccount("BDO", AccountKind.BANK, 5_000_00, forSpending = false),
                    NewAccount("Visa", AccountKind.CREDIT_CARD, 300_00, forSpending = false),
                ),
                PaySchedule.DEFAULT,
                since,
            )
        }
    }

    fun shown(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    fun waitFor(tag: String) = try {
        compose.waitUntil(10_000) { shown(tag) }
    } catch (e: ComposeTimeoutException) {
        // Says what was there instead.
        val there = compose.onAllNodes(SemanticsMatcher("has a tag") { SemanticsProperties.TestTag in it.config })
            .fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag] }
        throw AssertionError("Waited for $tag among $there", e)
    }

    fun waitForGone(tag: String) = compose.waitUntil(10_000) { !shown(tag) }

    fun node(tag: String) = compose.onNodeWithTag(tag)

    /** For something inside a form, which may still be opening and may have to be scrolled to. */
    fun field(tag: String): SemanticsNodeInteraction {
        waitFor(tag)
        return node(tag).performScrollTo()
    }

    /** Waits until it can be tapped too: a button is off until the records are read, which a finger is never ahead of. */
    fun click(tag: String) {
        waitFor(tag)
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag(tag) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        node(tag).performClick()
    }

    /** Every entry, on the other side of the calendar. */
    fun openTransactions() {
        compose.onNodeWithText("Calendar").performClick()
        click("calendar_TRANSACTIONS")
        waitFor("screen_Transactions")
    }

    /** Opens the log bar with the +, if it is not open yet. */
    fun openBar() {
        if (!shown("log_bar")) click("add_entry")
        waitFor("log_bar")
    }

    /** Opens the form of an entry, which only a saved entry, a loan or an installment has. */
    fun openForm(type: EntryType = EntryType.EXPENSE, door: Door = Door.ENTRY) {
        compose.runOnUiThread {
            app.asked = Asked.Open(Form.Entry(EntryDraft(date = LocalDate.now().toEpochDay(), type = type), door = door))
        }
        waitFor("screen_Entry")
    }

    /** For something in the content of a tab, which may lie behind the bars where a finger would hit those. */
    fun press(tag: String) {
        waitFor(tag)
        node(tag).performSemanticsAction(SemanticsActions.OnClick)
    }
}
