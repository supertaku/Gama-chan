package com.supertaku.gamachan.statistics

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import androidx.compose.ui.test.performClick
import com.supertaku.gamachan.log.readLog
import com.supertaku.gamachan.log.save
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class StatisticsFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }

    @Test
    fun statisticsOpensFromTransactionsAndClosesBackToThem() {
        test.setUp()
        test.openTransactions()
        test.press("statistics")

        test.waitFor("screen_Statistics")
        test.node("stats_spent").assertTextContains("₱0")
        test.field("stats_nothing")
        // Records began this month, so there is nowhere else to go.
        test.node("month_previous").assertIsNotEnabled()
        test.node("month_next").assertIsNotEnabled()

        test.click("close")
        test.waitFor("screen_Transactions")
    }

    @Test
    fun aCategoryOpensItsEntriesAndRandomOpensInPlace() {
        test.setUp()
        test.read {
            val book = test.app.store.snapshot()
            readLog("- 80 lunch Food Cash; - 50 Genshin Cash", book.accounts, book.entries, LocalDate.now()).cards.save(test.app.store)
        }
        test.openTransactions()
        test.press("statistics")
        test.waitFor("screen_Statistics")
        test.node("stats_spent").assertTextContains("₱130")

        val random = test.book().accounts.first { it.name == "Random" }.id
        test.field("stats_category_$random").performClick()
        test.waitFor("stats_in_random")
        test.field("stats_category_${test.id("Food")}").performClick()

        test.waitFor("screen_Transactions")
        test.waitFor("filter_clear")
        val ids = test.book().entries.associate { it.note to it.transaction.id }
        test.waitFor("entry_${ids["lunch"]}")
        test.node("entry_${ids["Genshin"]}").assertDoesNotExist()
    }
}
