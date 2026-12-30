package com.supertaku.gamachan.statistics

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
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
    fun statisticsOpensFromHistoryAndClosesBackToIt() {
        test.setUp()
        compose.onNodeWithText("History").performClick()
        test.press("statistics")

        test.waitFor("screen_Statistics")
        test.field("stats_out").assertTextContains("₱0.00")
        test.field("stats_nothing")
        // Records began this month, so there is nowhere else to go.
        test.node("month_previous").assertIsNotEnabled()
        test.node("month_next").assertIsNotEnabled()

        test.click("close")
        test.waitFor("screen_History")
    }
}
