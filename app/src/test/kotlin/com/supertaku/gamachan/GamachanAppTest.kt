package com.supertaku.gamachan

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.ui.theme.GamachanTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GamachanAppTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    // The tabs alone: MainActivity shows first-run setup before them.
    @Before
    fun showTabs() {
        compose.runOnUiThread { compose.activity.setContent { GamachanTheme { GamachanApp() } } }
    }

    // The two sides of the calendar are tabs of their own, with a tag.
    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and
        SemanticsMatcher.keyNotDefined(SemanticsProperties.TestTag)

    private fun tab(name: String) = compose.onNode(
        isTab and SemanticsMatcher("has text $name") { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == name } == true
        },
    )

    @Test
    fun showsFourTabsInSpecOrder() {
        val labels = compose.onAllNodes(isTab).fetchSemanticsNodes()
            .sortedBy { it.positionInRoot.x }
            .map { it.config[SemanticsProperties.Text].single().text }

        assertEquals(listOf("Home", "Calendar", "Plan", "Accounts"), labels)
    }

    @Test
    fun opensOnHome() {
        tab("Home").assertIsSelected()
        compose.onNodeWithTag("screen_Home").assertIsDisplayed()
    }

    @Test
    fun tappingEachTabShowsItsScreen() {
        for (name in listOf("Accounts", "Plan", "Calendar", "Home")) {
            tab(name).performClick()

            tab(name).assertIsSelected()
            compose.onNodeWithTag("screen_$name").assertIsDisplayed()
        }
    }

    @Test
    fun backFromAnotherTabReturnsHome() {
        tab("Plan").performClick()
        compose.onNodeWithTag("screen_Plan").assertIsDisplayed()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        compose.onNodeWithTag("screen_Home").assertIsDisplayed()
    }

    @Test
    fun cannotUseTheInternetAndIsNotBackedUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)

        assertFalse(Manifest.permission.INTERNET in info.requestedPermissions.orEmpty())
        assertEquals(0, context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }
}
