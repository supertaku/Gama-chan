package com.supertaku.gamachan.history

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.Event
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class CalendarFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }

    @Test
    fun theCalendarShowsTodaysEntriesAndKeepsTheSearch() {
        test.setUp()
        val cash = test.book().accounts.first { it.name == "Cash" }
        val food = test.book().accounts.first { it.name == "Food" }
        val coffee = test.read {
            val event = Event.Expense(Account(cash.id, cash.kind), Account(food.id, food.kind), 80_00)
            test.app.store.add(LocalDate.now(), event, "coffee")
        }
        compose.onNodeWithText("History").performClick()
        test.waitFor("month_chart")

        test.press("history_calendar")

        test.waitFor("picked_day")
        test.waitFor("entry_${coffee.id}")
        test.node("day_${LocalDate.now().toEpochDay()}").assertExists()
        // The three opening balances are on the day too.
        test.click("search_open")
        test.waitFor("search")
        test.node("search").performTextInput("coff")
        test.waitForGone("entry_1")
        test.node("month_spent").assertTextContains("₱80")
        test.node("entry_${coffee.id}").assertExists()
    }
}
