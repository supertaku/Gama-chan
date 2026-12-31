package com.supertaku.gamachan.setup

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.GamachanApplication
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import java.time.DayOfWeek
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SetupFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val store get() = ApplicationProvider.getApplicationContext<GamachanApplication>().store

    // The database refuses the main thread, which is where a test runs.
    private fun <T> read(block: () -> T): T = runBlocking(Dispatchers.IO) { block() }

    private fun waitFor(tag: String) =
        compose.waitUntil(10_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    private fun node(tag: String) = compose.onNodeWithTag(tag).performScrollTo()

    @Test
    fun finishingSavesAndOpensTheTabsForGood() {
        waitFor("screen_Setup")
        node("name_1").performTextInput("Cash")
        node("balance_1").performTextInput("1,250.50")
        node("add_account").performClick()
        node("name_2").performTextInput("BPI card")
        node("type_CREDIT_CARD_2").performClick()
        node("balance_2").performTextInput("300")
        node("pay_WEEKLY").performClick()
        node("weekday_MONDAY").performClick()
        assertEquals(emptyList<Any>(), read { store.accounts() })

        compose.onNodeWithTag("finish").performClick()

        waitFor("screen_Home")
        val accounts = read { store.accounts() }
        assertEquals(
            listOf("Cash", "BPI card"),
            accounts.filter { it.kind.countsInNetWorth }.map { it.name },
        )
        assertEquals(950_50L, read { store.ledger() }.netWorth())
        assertEquals(PaySchedule.Weekly(DayOfWeek.MONDAY), read { store.settings() }.paySchedule)

        compose.activityRule.scenario.recreate()

        waitFor("screen_Home")
        compose.onNodeWithTag("screen_Setup").assertDoesNotExist()
    }

    @Test
    fun whatWasTypedSurvivesRotation() {
        waitFor("screen_Setup")
        node("name_1").performTextInput("GCash")
        node("type_EWALLET_1").performClick()
        node("balance_1").performTextInput("80")
        node("spending_1").performClick()
        node("add_account").performClick()
        node("name_2").performTextInput("Cash")
        node("pay_MONTHLY").performClick()
        // The 15th and the last working day are picked to begin with.
        listOf(15, 31, 25).forEach { node("pay_day_$it").performClick() }

        compose.activityRule.scenario.recreate()

        waitFor("screen_Setup")
        node("name_1").assertTextContains("GCash")
        node("type_EWALLET_1").assertIsSelected()
        node("balance_1").assertTextContains("80")
        node("name_2").assertTextContains("Cash")
        node("pay_day_25").assertIsOn()
        node("pay_day_15").assertIsOff()
        assertEquals(emptyList<Any>(), read { store.accounts() })

        compose.onNodeWithTag("finish").performClick()

        waitFor("screen_Home")
        val wallet = read { store.accounts() }.first { it.name == "GCash" }
        assertEquals(AccountKind.EWALLET, wallet.kind)
        assertEquals(false, wallet.forSpending)
        assertEquals(PaySchedule.Monthly(setOf(25)), read { store.settings() }.paySchedule)
    }

    @Test
    fun doesNotFinishWithoutAName() {
        waitFor("screen_Setup")

        compose.onNodeWithTag("finish").performClick()

        compose.onNodeWithText("Give every account a name.").assertIsDisplayed()
        assertEquals(emptyList<Any>(), read { store.accounts() })
    }

    @Test
    fun aCardAsksForWhatIsOwedAndIsNeverForSpending() {
        waitFor("screen_Setup")
        node("spending_1").assertIsDisplayed()

        node("type_CREDIT_CARD_1").performClick()

        compose.onNodeWithTag("spending_1").assertDoesNotExist()
        compose.onNodeWithText("Leave out running installments. You can add them later.", substring = true)
            .assertExists()
    }
}
