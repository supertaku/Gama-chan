package com.supertaku.gamachan.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Payday
import com.supertaku.gamachan.goals.GoalDue
import com.supertaku.gamachan.history.HeaderButton
import com.supertaku.gamachan.plan.Due
import com.supertaku.gamachan.statistics.firstMonth
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.SectionSwitch
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.rise
import java.time.LocalDate
import java.time.YearMonth

/** How many months ahead the calendar goes. */
private const val MONTHS_AHEAD = 12L

/** What the calendar leads to. */
class CalendarActions(
    val onDue: (Due) -> Unit,
    val onGoalDue: (GoalDue) -> Unit,
    /** Records the money of a payday. */
    val onPayday: (Payday) -> Unit,
    /** Opens an entry, by itself or as the bill or payday it settled. */
    val onOpen: (Entry) -> Unit,
    val onSettled: (Entry) -> Unit,
    /** Opens a due date that is already paid. */
    val onAlready: (BillDue) -> Unit,
    /** With the day it is due, when one was picked. */
    val onAddBill: (LocalDate?) -> Unit,
    val onAddPayDate: () -> Unit,
    val onChangePayday: (Payday) -> Unit,
    /** Opens the days pay is expected on. */
    val onPaydays: () -> Unit,
    val onAhead: () -> Unit,
    val onStatistics: () -> Unit,
)

/** The month with what was spent and paid, what is due, and every payday. A tap on a day shows all there is on it. */
@Composable
fun CalendarScreen(
    book: Book,
    view: CalendarView,
    onView: (CalendarView) -> Unit,
    actions: CalendarActions,
    /** Left free before the first row and after the last, for the phone's bar and the tabs. */
    top: Dp,
    bottom: Dp,
    modifier: Modifier = Modifier,
) {
    val today = currentDay()
    val month = view.shownMonth(today)
    val shown = remember(book, month, today) { book.calendarMonth(month, today) }
    val first = remember(book, today) { book.firstMonth(today) }
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .testTag("screen_Calendar")
            .padding(start = 20.dp, top = top + 12.dp, end = 20.dp, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CalendarHeader(view.part, { onView(view.copy(part = it)) }) {
            HeaderButton(
                LiveIcons.Statistics,
                stringResource(R.string.statistics),
                "statistics",
                Sound.STATISTICS,
                onClick = actions.onStatistics,
            )
        }
        MonthOfMoney(
            shown,
            first,
            last = YearMonth.from(today).plusMonths(MONTHS_AHEAD),
            today = today,
            picked = view.shownDay,
            onMonth = { onView(view.copy(month = it.toString(), day = null)) },
            onDay = { onView(view.tapped(it)) },
            modifier = Modifier.rise(0),
        )
        val day = view.shownDay
        when {
            day != null -> DayCard(day, shown.days[day] ?: CalendarDay(), book, today, actions)
            month == YearMonth.from(today) -> AroundPayday(book, shown, today, actions)
            month > YearMonth.from(today) -> MonthToCome(book, shown, today, actions)
            else -> MonthGone(book, shown, today, actions)
        }
    }
}

/** The title of the tab with its [buttons], and the switch between the calendar and the transactions. */
@Composable
internal fun CalendarHeader(part: CalendarPart, onPart: (CalendarPart) -> Unit, buttons: @Composable RowScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.tab_calendar),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            buttons()
        }
        SectionSwitch(
            options = CalendarPart.entries,
            selected = part,
            name = { stringResource(it.label) },
            tag = { "calendar_${it.name}" },
            onPick = onPart,
            modifier = Modifier.zIndex(1f),
        )
    }
}
