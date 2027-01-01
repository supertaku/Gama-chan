package com.supertaku.gamachan.receipt

import android.net.Uri
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.engine.Event
import java.io.IOException
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** From a chosen picture to what is saved. The reader is made up, so no picture is needed. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class ReceiptFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }

    @Before
    fun setUp() = test.setUp()

    /** Entries after the three opening balances of setup. */
    private fun added() = test.book().entries.drop(3)

    // Each line on a row of its own, from the top.
    private fun choose(vararg lines: String) = read {
        lines.mapIndexed { index, line -> PrintedText(line, 200f, 20f + 40 * index, 20f * line.length, 30f) }
    }

    private fun read(reader: ReceiptReader) {
        compose.runOnUiThread {
            test.app.receipts.today = { LocalDate.of(2026, 12, 30) }
            test.app.receipts.reader = reader
            test.app.receipts.chosen(Uri.parse("file:///made-up"))
        }
    }

    private fun value(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)

    private fun back() {
        // Whatever takes Back must be on screen first.
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    }

    @Test
    fun aPictureOpensACardToCheckThenSaves() {
        test.openBar()
        test.node("log_bar").performTextInput("- 50 lunch")
        choose("Acme Grocery", "TOTAL 125.00")
        test.waitFor("screen_Confirm")

        value("photo_note").assertTextEquals("Read from a photo. Check it before you save.")
        value("photo_no_date").assertTextEquals("No date was found, so it is set to today.")
        value("card_0_amount").assertTextEquals("₱125")
        assertEquals(emptyList<Any>(), added())

        test.field("card_0_account_${test.id("Cash")}").performClick()
        test.click("save")
        test.waitForGone("screen_Confirm")

        assertEquals("Acme Grocery", added().single().note)
        // What was typed in the log bar was no part of the receipt.
        test.openBar()
        test.node("log_bar").assertTextContains("- 50 lunch")
    }

    @Test
    fun closingThePhotoCardAsksFirstAndSavesNothing() {
        test.openBar()
        test.node("log_bar").performTextInput("- 50 lunch")
        choose("Acme Grocery", "TOTAL 125.00")
        test.waitFor("screen_Confirm")

        back()
        test.click("discard")
        test.waitForGone("screen_Confirm")

        assertEquals(emptyList<Any>(), added())
        test.openBar()
        test.node("log_bar").assertTextContains("- 50 lunch")
    }

    @Test
    fun aDateThatCouldBeTwoIsAskedBeforeItCanBeSaved() {
        choose("Acme Grocery", "Date: 03/04/2026", "TOTAL 125.00")
        test.waitFor("screen_Confirm")
        test.field("card_0_account_${test.id("Cash")}").performClick()

        test.node("save").assertIsNotEnabled()
        test.field("date_pick_1").performClick()
        test.click("save")
        test.waitForGone("screen_Confirm")

        val day = added().single().transaction.date
        assertEquals(LocalDate.of(2026, 4, 3), day)
    }

    @Test
    fun aFeeIsSaidOnTheCard() {
        choose("You have sent", "Amount 500.00", "Fee 15.00")
        test.waitFor("screen_Confirm")

        value("photo_fee").assertTextEquals("Includes a fee of ₱15.")
        value("card_0_amount").assertTextEquals("₱515")
    }

    @Test
    fun whatCannotBeReadIsTypedInBoxesAsInTheLogBar() {
        test.openBar()
        test.node("log_bar").performTextInput("- 50 lunch")
        read { throw IOException("not a picture") }
        test.waitFor("screen_Typing")
        test.node("type_EXPENSE").assertDoesNotExist()
        test.node("save").assertIsNotEnabled()
        test.node("type_another").assertIsNotEnabled()

        test.node("type_box_0").performTextInput("- 80 coffee Food Ca")
        test.node("offer_name_Cash").performClick()
        test.node("type_box_0").assertTextContains("80 coffee Food Cash", substring = true)
        test.field("type_another").performClick()
        test.node("type_box_1").performTextInput("- 120 rice Food Cash")
        test.field("type_another").performClick()
        // One left empty is no entry, and one can be taken away again.
        test.node("type_box_2").assertExists()
        test.click("save")
        test.waitForGone("screen_Typing")

        assertEquals(listOf(80_00L, 120_00L), added().map { (it.transaction.event as Event.Expense).amount })
        test.openBar()
        test.node("log_bar").assertTextContains("- 50 lunch")
    }

    @Test
    fun whatIsMissingInABoxIsAskedThere() {
        read { throw IOException("not a picture") }
        test.waitFor("screen_Typing")
        test.node("type_box_0").performTextInput("- 125 groceries")
        test.click("save")
        test.waitFor("message")
        compose.onNodeWithText("Which account? Pick one").assertExists()
        assertEquals(emptyList<Any>(), added())
    }

    @Test
    fun aPictureThatCannotBeReadSaysSo() {
        read { throw IOException("not a picture") }
        test.waitFor("screen_Typing")

        value("photo_failed").assertTextEquals("Gama-chan couldn't read this one. Please type it for him.")

        // Nothing was typed, so closing does not ask.
        back()
        test.waitForGone("screen_Typing")
        assertEquals(emptyList<Any>(), added())
    }
}
