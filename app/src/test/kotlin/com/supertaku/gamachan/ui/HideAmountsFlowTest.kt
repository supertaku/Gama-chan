package com.supertaku.gamachan.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** With amounts hidden, no tab shows or says one. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class HideAmountsFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }

    @After
    fun tearDown() {
        amountsHidden = false
    }

    // What is shown and what a screen reader is told. Text being typed is not looked at.
    private val showsMoney = SemanticsMatcher("shows an amount") { node ->
        val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        texts.any { Regex("""₱\s*\d""").containsMatchIn(it) }
    }

    private fun amounts() = compose.onAllNodes(showsMoney, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun noneShown() {
        compose.waitForIdle()
        compose.waitUntil(10_000) { amounts() == 0 }
    }

    @Test
    fun theEyeOnHomeCoversEveryTab() {
        test.setUp()
        compose.waitUntil(10_000) { amounts() > 0 }

        test.press("hide_amounts")
        compose.waitUntil(10_000) { test.read { test.app.store.settings().hideAmounts } }
        noneShown()
        listOf("Accounts", "Plan", "Calendar", "Home").forEach { tab ->
            compose.onNode(hasText(tab) and hasClickAction()).performClick()
            noneShown()
        }

        test.press("hide_amounts")
        compose.waitUntil(10_000) { amounts() > 0 }
    }
}
