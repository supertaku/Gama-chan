package com.supertaku.gamachan.widget

import android.util.TypedValue
import androidx.annotation.RequiresApi
import android.animation.ValueAnimator
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.supertaku.gamachan.R

/** From this height, Gama-chan sits on the button instead of beside it. */
private const val TALL = 140

/** From this height, which one row has on most phones, he is larger. */
private const val ROOMY = 88

/** From this width there is room for words beside him. */
private const val WIDE = 220

/** A button for the phone's home screen that opens the log bar. It shows nothing of the records. */
class QuickAddWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { show(context, appWidgetManager, it, appWidgetManager.getAppWidgetOptions(it)) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        // Later phones pick from the sizes they were given.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) show(context, appWidgetManager, appWidgetId, newOptions)
    }

    private fun show(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            RemoteViews(
                // The phone takes the nearest one that fits, so each width needs each height.
                buildMap {
                    for (width in listOf(100, WIDE)) {
                        val words = width == WIDE
                        put(SizeF(width.toFloat(), 40f), views(context, tall = false, words = words))
                        put(SizeF(width.toFloat(), ROOMY.toFloat()), views(context, tall = false, words = words).larger())
                        put(SizeF(width.toFloat(), TALL.toFloat()), views(context, tall = true, words = true))
                    }
                },
            )
        } else {
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, WIDE)
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            views(context, tall = height >= TALL, words = height >= TALL || width >= WIDE)
        }
        manager.updateAppWidget(id, views)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun RemoteViews.larger(): RemoteViews = apply {
        setViewLayoutWidth(R.id.widget_gama, 94f, TypedValue.COMPLEX_UNIT_DIP)
        setViewLayoutHeight(R.id.widget_gama, 94f, TypedValue.COMPLEX_UNIT_DIP)
        setViewLayoutMargin(R.id.widget_text, RemoteViews.MARGIN_START, 102f, TypedValue.COMPLEX_UNIT_DIP)
    }

    private fun views(context: Context, tall: Boolean, words: Boolean): RemoteViews {
        val views = RemoteViews(
            context.packageName,
            if (tall) R.layout.widget_quick_add_tall else R.layout.widget_quick_add,
        )
        views.setViewVisibility(R.id.widget_text, if (words) View.VISIBLE else View.GONE)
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
