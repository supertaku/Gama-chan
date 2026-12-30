package com.supertaku.gamachan.remind

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.supertaku.gamachan.GamachanApplication
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

/** When in the day reminders come. The phone may hold one back a while to save battery. */
private const val HOUR = 9
private const val CHANNEL = "reminders"
private const val NOTIFICATION = 1
private const val PREFS = "reminders"
private const val SHOWN = "shown"

/**
 * One alarm at a time, for the next day with something to say. It is set again after every change, after
 * each reminder, and after a restart. Amounts are never shown in a notification.
 */
object Reminders {
    /** Sets the alarm, or takes it away if there is nothing ahead. A time already past rings at once. */
    fun schedule(context: Context, book: Book, today: LocalDate = LocalDate.now()) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val alarm = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val day = nextReminderDay(book.reminding(today), today, shown(context))
        if (day == null) {
            alarms.cancel(alarm)
        } else {
            val at = day.atTime(HOUR, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            // Not an exact alarm, which would need a permission of its own.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
        }
    }

    /** Says what [today] has, then sets the alarm for the next time. */
    fun remind(context: Context, book: Book, today: LocalDate = LocalDate.now()) {
        val due = remindersOn(book.reminding(today), today)
        if (due.isNotEmpty()) {
            show(context, due.joinToString("\n") { context.getString(it.message(today), it.name) })
            // Noted even if notifications are off, or the alarm would ring again at once.
            preferences(context).edit().putLong(SHOWN, today.toEpochDay()).apply()
        }
        schedule(context, book, today)
    }

    private fun show(context: Context, text: String) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.reminder_channel),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        // The same intent the launcher uses, so an app that is already open is brought forward.
        val open = Intent.makeMainActivity(ComponentName(context, MainActivity::class.java))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Does nothing if the owner has not allowed notifications.
        notifications.notify(
            NOTIFICATION,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_plan)
                .setContentTitle(context.getString(R.string.reminder_channel))
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun preferences(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun shown(context: Context): LocalDate? {
        val saved = preferences(context)
        return if (saved.contains(SHOWN)) LocalDate.ofEpochDay(saved.getLong(SHOWN, 0)) else null
    }
}

/** The alarm set by [Reminders.schedule]. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) =
        withBook(context) { app, book -> Reminders.remind(app, book) }
}

/** A restart, an update or a changed clock loses or misplaces the alarm, so it is set again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) =
        withBook(context) { app, book -> Reminders.schedule(app, book) }
}

// Reading the database takes a moment, so the broadcast is held open while it is done.
private fun BroadcastReceiver.withBook(context: Context, action: (Context, Book) -> Unit) {
    val app = context.applicationContext as GamachanApplication
    val pending = goAsync()
    app.saving.launch {
        try {
            val book = app.store.snapshot()
            if (book.settings.setupFinished) action(app, book)
        } finally {
            pending.finish()
        }
    }
}
