package com.supertaku.gamachan.calendar

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.plan.Mark
import com.supertaku.gamachan.ui.MINUS
import com.supertaku.gamachan.ui.MonthDay
import com.supertaku.gamachan.ui.MonthGrid
import com.supertaku.gamachan.ui.compactPesos
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.headingDay
import com.supertaku.gamachan.ui.largeLetters
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.Gold
import com.supertaku.gamachan.ui.theme.OnGold
import java.time.LocalDate
import java.time.YearMonth

/** Below this many dp a day's amount does not fit in its square, so a dot stands for it. */
private const val NARROW_DP = 360

/** The most dots that fit under a day. The day itself lists the rest. */
private const val MOST_DOTS = 4

/** A dot for something, in its colour. A ring is for what is paid already. */
private data class Dot(val color: Color, val paid: Boolean)

/**
 * The month: what was spent on each day, a dot for each kind of thing still due and a ring for what was paid, and the
 * paydays in gold, paler while they are only expected.
 */
@Composable
internal fun MonthOfMoney(
    shown: CalendarMonth,
    first: YearMonth,
    last: YearMonth,
    today: LocalDate,
    picked: LocalDate?,
    onMonth: (YearMonth) -> Unit,
    onDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val narrow = largeLetters() || width < NARROW_DP.dp
    // The closest payday is as gold as one that came: it is the one everything counts up to.
    val next = shown.pays.firstOrNull { it.state == PayState.EXPECTED }?.takeIf { shown.month == YearMonth.from(today) }
    val card = MaterialTheme.colorScheme.surfaceContainer

    MonthGrid(shown.month, first, last, onMonth, modifier.testTag("calendar"), foot = { Keys(shown) }) { date, room ->
        val day = shown.days[date] ?: CalendarDay()
        val pay = day.pays.firstOrNull()
        val pale = pay != null && pay.state == PayState.EXPECTED && pay != next
        MonthDay(
            date,
            today,
            picked = date == picked,
            spoken = dayWords(date, day, today),
            onClick = { onDay(date) },
            modifier = room,
            tall = true,
            fill = if (pay == null) null else if (pale) Gold.copy(alpha = 0.3f).compositeOver(card) else Gold,
            onFill = if (pay == null) null else if (pale) MaterialTheme.colorScheme.onSurface else OnGold,
        ) { ink ->
            val spent = day.spent
            if (spent != 0L && !narrow) {
                Text(
                    (if (spent < 0) "+" else MINUS) + compactPesos(spent),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                    color = ink,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
            val dots = listOfNotNull(Dot(ink, paid = false).takeIf { spent != 0L && narrow }) +
                day.ahead.map { it.mark }.distinct().sorted().map { Dot(it.color, paid = false) } +
                day.paid.map { Dot(it.color, paid = true) }
            Row(Modifier.height(7.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                dots.take(MOST_DOTS).forEach { DotOf(it.color, it.paid) }
            }
        }
    }
}

@Composable
private fun DotOf(color: Color, paid: Boolean) {
    val dot = Modifier.size(7.dp)
    Spacer(if (paid) dot.border(1.5.dp, color, CircleShape) else dot.background(color, CircleShape))
}

/** What the colours stand for, only of those that are there. */
@Composable
private fun Keys(shown: CalendarMonth) {
    val marks = shown.days.values.flatMap { day -> day.ahead.map { it.mark } + day.paid }.distinct().sorted()
    val paid = shown.days.values.any { it.paid.isNotEmpty() }
    if (marks.isEmpty() && shown.pays.isEmpty()) return
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 10.dp, top = 8.dp, end = 10.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (shown.pays.isNotEmpty()) Key(Gold, R.string.payday_header)
        marks.forEach { mark: Mark -> Key(mark.color, mark.label) }
        if (paid) Key(MaterialTheme.colorScheme.onSurface, R.string.calendar_paid, ring = true)
    }
}

@Composable
private fun Key(color: Color, @StringRes label: Int, ring: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        DotOf(color, ring)
        Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = softer())
    }
}

/** A day in words, for a screen reader. */
@Composable
private fun dayWords(date: LocalDate, day: CalendarDay, today: LocalDate): String {
    val pay = day.pays.firstOrNull()
    val spent = day.spent
    val words = listOfNotNull(
        pay?.let {
            stringResource(if (it.state == PayState.EXPECTED) R.string.calendar_pay_expected else R.string.payday_header)
        },
        when {
            spent > 0 -> stringResource(R.string.calendar_spent, formatPesos(spent))
            spent < 0 -> stringResource(R.string.calendar_back, formatPesos(-spent))
            else -> null
        },
        day.ahead.takeIf { it.isNotEmpty() }?.joinToString { it.name + " " + formatPesos(it.amount) },
        if (day.paid.isEmpty()) null else stringResource(R.string.calendar_paid),
    )
    val said = words.ifEmpty { listOf(stringResource(if (date > today) R.string.nothing_due else R.string.calendar_nothing)) }
    return (listOf(headingDay(LocalResources.current, date, today)) + said).joinToString(", ")
}
