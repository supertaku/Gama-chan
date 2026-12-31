package com.supertaku.gamachan.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NewDayTest {
    @get:Rule
    val compose = createComposeRule()

    private var typed = 0

    // As the screens are: laid out on their own inside another, and nothing that is given to them changes.
    @Composable
    private fun Screen() = BoxWithConstraints {
        val kept = remember { ++typed }
        Text("${currentDay()} $kept", Modifier.testTag("day"))
    }

    @Test
    fun aNewDayReachesEveryScreenAndNothingTypedIsLost() {
        var day by mutableStateOf(LocalDate.of(2026, 12, 31))
        compose.setContent { CompositionLocalProvider(LocalDay provides day) { Screen() } }
        compose.onNodeWithTag("day").assertTextEquals("2026-12-31 1")
        day = day.plusDays(1)
        compose.waitForIdle()
        compose.onNodeWithTag("day").assertTextEquals("2027-01-01 1")
    }
}
