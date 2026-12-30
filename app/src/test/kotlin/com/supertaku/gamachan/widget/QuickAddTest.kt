package com.supertaku.gamachan.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.GamachanApplication
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The widget and the screen it opens. */
@RunWith(RobolectricTestRunner::class)
class QuickAddTest {

    private val app = ApplicationProvider.getApplicationContext<Context>() as GamachanApplication

    @Test
    fun itsButtonShowsNoAmountAndOpensTheQuickAddScreen() {
        val widgets = shadowOf(AppWidgetManager.getInstance(app))
        val id = widgets.createWidget(QuickAddWidget::class.java, R.layout.widget_quick_add)
        val widget = widgets.getViewFor(id)
        val button = widget.findViewById<View>(R.id.widget_add)
        assertEquals("Add entry", widget.findViewById<TextView>(R.id.widget_text).text.toString())

        button.performClick()

        val started = shadowOf(app).nextStartedActivity
        assertEquals(QuickAddActivity::class.java.name, started.component?.className)
    }

    @Test
    fun theScreenAsksForTheLogBarAndBringsTheAppUpAsItsIconDoes() {
        val activity = Robolectric.buildActivity(QuickAddActivity::class.java).create().get()

        assertTrue(app.quickAdd)
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component?.className)
        assertEquals(Intent.ACTION_MAIN, started.action)
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(activity.isFinishing)
    }
}
