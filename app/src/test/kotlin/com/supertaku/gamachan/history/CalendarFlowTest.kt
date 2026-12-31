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
    fun aDayShowsItsEntriesAndTransactionsFindThem() {
        test.setUp()
        val cash = test.book().accounts.first { it.name == "Cash" }
        val food = test.book().accounts.first { it.name == "Food" }
        val coffee = test.read {
            val event = Event.Expense(Account(cash.id, cash.kind), Account(food.id, food.kind), 80_00)
            test.app.store.add(LocalDate.now(), event, "coffee")
        }
        val day = LocalDate.now().toEpochDay()
        compose.onNodeWithText("Calendar").performClick()
        test.press("day_$day")

        test.waitFor("picked_day")
        test.waitFor("entry_${coffee.id}")
        // What the accounts started with is on their own pages.
        test.node("entry_1").assertDoesNotExist()

        test.click("calendar_TRANSACTIONS")
        test.waitFor("month_chart")
        test.click("search_open")
        test.waitFor("search")
        test.node("search").performTextInput("coff")
        test.node("month_spent").assertTextContains("₱80")
        test.node("entry_${coffee.id}").assertExists()

        // The day is still picked on the way back.
        test.click("calendar_CALENDAR")
        test.waitFor("picked_day")
    }
}
