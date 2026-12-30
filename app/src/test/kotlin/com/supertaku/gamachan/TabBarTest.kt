package com.supertaku.gamachan

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.ui.RubberBand
import com.supertaku.gamachan.ui.rememberRubberBand
import com.supertaku.gamachan.ui.rubberBand
import com.supertaku.gamachan.ui.theme.GamachanTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class TabBarTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var selected by mutableStateOf(Tab.Home)
    private lateinit var band: RubberBand

    @Before
    fun showBar() = compose.setContent {
        GamachanTheme {
            band = rememberRubberBand()
            Box(Modifier.padding(40.dp)) { TabBar(selected, { selected = it }, band) }
        }
    }

    private fun tab(name: String) = compose.onNodeWithText(name)

    @Test
    fun aTapChangesTabs() {
        tab("Plan").performClick()

        tab("Plan").assertIsSelected()
        tab("Home").assertIsNotSelected()
        assertEquals(Tab.Plan, selected)
    }

    @Test
    fun aFingerThatSlipsLessThanSixDpStillTaps() {
        tab("Accounts").performTouchInput {
            down(center)
            moveBy(Offset(3.dp.toPx(), 3.dp.toPx()))
            up()
        }

        compose.runOnIdle { assertEquals(Tab.Accounts, selected) }
    }

    @Test
    fun aDragMovesTheBarAndNeverChangesTabs() {
        // It ends on the tab it began on, where a tap would have counted.
        tab("Accounts").performTouchInput {
            down(center)
            moveBy(Offset(30.dp.toPx(), 0f))
        }

        val expected = with(compose.density) { rubberBand(30.dp.toPx(), 26.dp.toPx()) }
        compose.runOnIdle {
            assertEquals(expected, band.offset.x, 0.5f)
            assertEquals(0f, band.offset.y, 0.5f)
        }

        tab("Accounts").performTouchInput { up() }

        compose.runOnIdle {
            assertEquals(Offset.Zero, band.offset)
            assertEquals(Tab.Home, selected)
        }
    }

    @Test
    fun aGestureThePhoneTakesOverLetsTheBarGoToo() {
        tab("Plan").performTouchInput {
            down(center)
            moveBy(Offset(0f, 30.dp.toPx()))
            cancel()
        }

        compose.runOnIdle {
            assertEquals(Offset.Zero, band.offset)
            assertEquals(Tab.Home, selected)
        }
    }
}
