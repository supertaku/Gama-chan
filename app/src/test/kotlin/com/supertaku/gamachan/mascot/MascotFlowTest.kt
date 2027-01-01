package com.supertaku.gamachan.mascot

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Gama-chan on Home and in Settings, through the whole app. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class MascotFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }

    @Before
    fun setUp() {
        test.setUp()
        waitForLine(NOTHING_SPENT)
    }

    private fun waitForLine(part: String) = waitForLine(listOf(part))

    private fun waitForLine(parts: List<String>) {
        fun said() = compose.onAllNodes(hasTestTag("mascot_bubble")).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.joinToString { it.text }
        try {
            compose.waitUntil(10_000) { parts.any { it in said() } }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("Waited for $parts but he says \"${said()}\"", e)
        }
    }

    private fun log(text: String) {
        test.openBar()
        test.node("log_bar").performTextInput(text)
        test.click("log_send")
        test.waitForGone("log_bar")
    }

    @Test
    fun aTapSaysWhyHeIsThisSize() {
        val config = test.node("mascot").fetchSemanticsNode().config
        // He is one button and his bubble is another.
        assertEquals(listOf("Gama-chan"), config[SemanticsProperties.ContentDescription])
        assertEquals("hear why he is this size", config[SemanticsActions.OnClick].label)

        test.press("mascot")

        waitForLine("day 1 of 14")
    }

    @Test
    fun anEntryIsAnsweredAndUndoTakesTheAnswerBack() {
        log("- 80 coffee Cash")
        waitForLine("₱80 on Coffee")

        test.click("undo")
        waitForLine(NOTHING_SPENT)
    }

    @Test
    fun hisJokesAreTurnedOffInTheSettings() {
        test.press("settings")
        test.field("settings_jokes").assertIsOn()
        test.field("settings_jokes").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag("settings_jokes") and isOff()).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(true, test.book().settings.jokesMuted)

        // He still has something useful to say.
        test.click("close")
        test.waitFor("screen_Home")
        waitForLine(NOTHING_SPENT)
    }

    @Test
    fun aTapOnHisBubbleSaysTheNextThing() {
        // With nothing noticed yet, the day is all there is.
        test.press("mascot_bubble")
        waitForLine("That's all for today!")
        test.press("mascot_bubble")
        waitForLine(NOTHING_SPENT)
    }

    private companion object {
        /** Which of the two it is depends on the day. */
        val NOTHING_SPENT = listOf("spent today", "spent anything today")
    }
}
