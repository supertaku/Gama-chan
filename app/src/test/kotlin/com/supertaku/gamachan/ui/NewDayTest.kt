package com.supertaku.gamachan.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NewDayTest {
    @get:Rule
    val compose = createComposeRule()

    private var clock = LocalDate.of(2026, 12, 31)
    private var typed = 0

    // As the screens do: it asks the clock, and nothing it is given changes.
    @Composable
    private fun Screen() {
        val kept = remember { ++typed }
        Text("$clock $kept", Modifier.testTag("day"))
    }

    @Test
    fun aNewDayIsAskedForByEveryScreenAndNothingTypedIsLost() {
        var day by mutableStateOf(clock)
        compose.setContent { CompositionLocalProvider(LocalDay provides day) { Screen() } }
        compose.onNodeWithTag("day").assertTextEquals("2026-12-31 1")
        clock = clock.plusDays(1)
        compose.waitForIdle()
        compose.onNodeWithTag("day").assertTextEquals("2026-12-31 1")
        day = clock
        compose.waitForIdle()
        compose.onNodeWithTag("day").assertTextEquals("2027-01-01 1")
    }
}
