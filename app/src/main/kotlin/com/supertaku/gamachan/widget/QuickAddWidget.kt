package com.supertaku.gamachan.widget

import android.animation.ValueAnimator
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.supertaku.gamachan.R

/** Gama-chan on the phone's home screen. A tap on him opens the log bar. He shows nothing of the records. */
class QuickAddWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetManager.updateAppWidget(appWidgetIds, views(context))
    }

    private fun views(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_quick_add)
        // He keeps still, as in the layout, on a phone that shows no animations.
        if (ValueAnimator.areAnimatorsEnabled()) views.setImageViewResource(R.id.widget_gama, R.drawable.gama_waits)
        views.setOnClickPendingIntent(
            R.id.widget_add,
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, QuickAddActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        return views
    }

    companion object {
        /** A phone that force-stops the app forgets what its widgets open. This tells it again. */
        fun renew(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, QuickAddWidget::class.java))
            if (ids.isNotEmpty()) QuickAddWidget().onUpdate(context, manager, ids)
        }
    }
}
