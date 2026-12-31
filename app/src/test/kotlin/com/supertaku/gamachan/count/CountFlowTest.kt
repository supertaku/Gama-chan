package com.supertaku.gamachan.count

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class CountFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }

    private fun cash() = test.book().run { balance(accounts.first { it.name == "Cash" }) }

    @Test
    fun countingFromAccountsSavesTheDifferenceAndShowsHomeWithUndo() {
        test.setUp()
        compose.onNodeWithText("Accounts").performClick()
        test.press("count_cash")

        test.field("count_Cash").performTextInput("800")
        test.click("save")

        test.waitFor("screen_Home")
        test.waitFor("undo")
        assertEquals(800_00L, cash())

        test.click("undo")
        compose.waitUntil(10_000) { cash() == 1_000_00L }
    }

    @Test
    fun afterDaysAwayBalancesAreTypedOnceOnOneScreen() {
        test.read {
            test.app.store.finishSetup(
                listOf(NewAccount("Cash", AccountKind.CASH, 1_000_00, forSpending = true)),
                PaySchedule.DEFAULT,
                LocalDate.now().minusDays(9),
            )
        }
        test.waitFor("gap_card")

        test.press("gap_retype")
        test.field("count_Cash").performTextInput("700")
        test.click("save")

        test.waitFor("screen_Home")
        test.waitForGone("gap_card")
        assertEquals(700_00L, cash())
    }
}
