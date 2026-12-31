package com.supertaku.gamachan.remind

import android.app.Notification
import android.app.NotificationManager
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.GamachanApplication
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.plan.Repeat
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The notification itself, closed and opened. */
@RunWith(RobolectricTestRunner::class)
class RemindersTest {

    private val app: GamachanApplication = ApplicationProvider.getApplicationContext()
    private val today: LocalDate = LocalDate.of(2027, 1, 7)

    private fun remindOf(vararg bills: Pair<String, LocalDate>): Notification {
        val book = runBlocking(Dispatchers.IO) {
            app.store.finishSetup(
                listOf(NewAccount("Cash", AccountKind.CASH, 9_000_00, forSpending = true)),
                PaySchedule.DEFAULT,
                today,
            )
            val accounts = app.store.snapshot().accounts
            fun id(name: String) = accounts.first { it.name == name }.id
            for ((name, due) in bills) {
                app.store.savePlanned(
                    PlannedRow(
                        name = name,
                        amount = 1_234_00,
                        firstDue = due.toEpochDay(),
                        repeats = Repeat.ONCE.code,
                        accountId = id("Cash"),
                        categoryId = id("Bills"),
                    ),
                )
            }
            app.store.snapshot()
        }
        Reminders.remind(app, book, today)
        return shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single()
    }

    /** The title and the text, as shown and as told to a watch or a screen reader. */
    private fun Notification.words(): Pair<String, String> {
        val told = extras.getCharSequence(Notification.EXTRA_TITLE).toString() to
            extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        val open = bigContentView.apply(app, FrameLayout(app))
        fun shown(id: Int) = open.findViewById<TextView>(id).text.toString()
        assertEquals(told, shown(R.id.reminder_title) to shown(R.id.reminder_text))
        assertEquals(View.VISIBLE, open.findViewById<View>(R.id.reminder_gama).visibility)
        return told
    }

    @Test
    fun oneBillIsTheTitleWithAWordFromGamaChan() {
        val (title, text) = remindOf("Electricity" to today.plusDays(1)).words()

        assertEquals("Electricity is due tomorrow.", title)
        assertEquals("Cash has enough for it. Mark it as ready.", text)
    }

    @Test
    fun severalAreCountedAndListedWithoutAmounts() {
        val (title, text) = remindOf("Rent" to today, "Water" to today.minusDays(1)).words()

        assertEquals("2 reminders", title)
        assertEquals(setOf("Rent is due today. Cash has enough for it. Mark it as ready.", "Water was due yesterday."), text.lines().toSet())
        assertFalse("1,234" in title + text)
    }
}
