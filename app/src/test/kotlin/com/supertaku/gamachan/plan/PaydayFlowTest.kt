package com.supertaku.gamachan.plan

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTextReplacement
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.data.confirmPayday
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.settings.savePayday
import com.supertaku.gamachan.setup.PayChoice
import com.supertaku.gamachan.setup.SetupDraft
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pay that has come, through the whole app. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class PaydayFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }
    private val today = LocalDate.now()

    /** Paid every week on this weekday. The last pay is confirmed, and the one of today is not. */
    @Before
    fun setUp() {
        test.setUp(today.minusDays(9))
        test.read {
            val store = test.app.store
            fun account(name: String) = store.accounts().first { it.name == name }.let { Account(it.id, it.kind) }
            SetupDraft(pay = PayChoice.WEEKLY, weekday = today.dayOfWeek, payInto = account("Cash").id)
                .savePayday(store, today.minusDays(8))
            val last = today.minusWeeks(1)
            store.confirmPayday(last, last, Event.Income(account("Cash"), account("Salary"), 14_000_00), "", today)
        }
    }

    @Test
    fun payIsConfirmedFromHomeWithTheLastAmountFilledIn() {
        val row = "home_payday_${today.toEpochDay()}"
        // Until the last pay has reached the screen, there is no amount to fill in.
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag(row) and hasText("14,000", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        test.press(row)
        test.waitFor("screen_Sweldo")
        test.node("amount").assertTextContains("14,000.00", substring = true)
        test.node("amount").performTextReplacement("15000")
        test.click("save")
        test.waitForGone("screen_Sweldo")

        val pay = test.book().entries.last().transaction.event as Event.Income
        assertEquals(15_000_00L, pay.amount)
        assertEquals(AccountKind.CASH, pay.to.kind)
        test.waitForGone(row)
    }
}
