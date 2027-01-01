package com.supertaku.gamachan.guide

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.ui.theme.GamachanTheme
import com.supertaku.gamachan.ui.theme.LocalMotion
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The picture of how money goes through the app. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class MoneyMapTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun everyPartHasItsList(letters: Float) {
        compose.setContent {
            val density = LocalDensity.current.density
            GamachanTheme {
                CompositionLocalProvider(LocalMotion provides false, LocalDensity provides Density(density, letters)) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { MoneyMap() }
                }
            }
        }
        listOf("Bills", "Installments", "Loans", "Goals", "Cushion", "Food", "Transport", "Fun").forEach {
            compose.onNode(hasText(it)).assertHeightIsAtLeast(30.dp)
        }
    }

    @Test
    fun whatIsTakenOffAndWhatIsLeftAreListedSideBySide() = everyPartHasItsList(1f)

    @Test
    fun theyAreListedWithLargeLettersToo() = everyPartHasItsList(1.5f)
}
