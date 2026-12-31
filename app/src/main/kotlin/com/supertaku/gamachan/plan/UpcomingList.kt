package com.supertaku.gamachan.plan

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ahead.canLookAhead
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.Payday
import com.supertaku.gamachan.goals.GoalDue
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.DateTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.HeadingAdd
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.MonthDay
import com.supertaku.gamachan.ui.MonthGrid
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.headingDay
import com.supertaku.gamachan.ui.looks
import com.supertaku.gamachan.ui.onTile
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.CardLook
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.Gold
import com.supertaku.gamachan.ui.theme.IOweLook
import com.supertaku.gamachan.ui.theme.LocalLook
import com.supertaku.gamachan.ui.theme.OnGold
import com.supertaku.gamachan.ui.theme.goalLook
import com.supertaku.gamachan.ui.tile
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** How many months ahead the calendar goes. */
private const val MONTHS_AHEAD = 12L

/** The Upcoming part of the Plan tab: a calendar of what is due, and lists of it around the next payday. */
@Composable
internal fun UpcomingList(
    book: Book,
    onDue: (Due) -> Unit,
    onGoalDue: (GoalDue) -> Unit,
    onPayday: (Payday) -> Unit,
    /** With the day it is due, when one was picked. */
    onAddBill: (LocalDate?) -> Unit,
    onAddPayDate: () -> Unit,
    onChangePayday: (Payday) -> Unit,
    onPaydays: () -> Unit,
    onAhead: () -> Unit,
) {
    val today = LocalDate.now()
    val upcoming = remember(book, today) { book.upcoming(today) }
    val looks = remember(book) { book.looks() }
    val next = upcoming.payday
    // One that has come counts until its pay is confirmed.
    val paydays = upcoming.late + listOfNotNull(next)
    // Kept as text and a number, which a rotation can keep too.
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    val month = shown?.let(YearMonth::parse) ?: YearMonth.from(today)
    val days = remember(book, month, today) { book.dueDays(month, today) }
    val day = picked?.let(LocalDate::ofEpochDay)

    DueCalendar(
        days,
        paydays.map { it.date }.toSet(),
        today,
        day,
        onMonth = {
            shown = it.toString()
            picked = null
        },
        // A second tap goes back to the lists.
        onDay = { picked = it.toEpochDay().takeIf { key -> key != picked } },
        modifier = Modifier.rise(0),
    )

    val lastPay = remember(book) { book.lastPay() }
    val add = HeadingAdd(stringResource(R.string.add_bill), "add_planned") { onAddBill(day) }

    @Composable
    fun Rows(list: List<Coming>) = ComingRows(list, looks, today, onDue, onGoalDue)

    if (day != null) {
        val list = days.days[day].orEmpty()
        FloatingCard(Modifier.testTag("due_on_day")) {
            // Not below zero: some of it may only be set aside.
            CardHeading(
                headingDay(LocalResources.current, day, today),
                list.takeIf { it.isNotEmpty() }?.let { all -> formatPesos(all.sumOf { it.amount }) },
                "total_day",
                add,
            )
            val pays = paydays.filter { it.date == day }
            pays.forEach { pay ->
                val note = when {
                    pay == next -> R.string.pay_counts
                    day == today -> R.string.pay_due_today
                    else -> R.string.pay_late
                }
                PayRow(pay, note, lastPay, today, "payday_day") { onPayday(pay) }
            }
            if (list.isNotEmpty() || pays.isEmpty()) Rows(list)
        }
    } else {
        FloatingCard(Modifier.rise(1)) {
            val title = if (next == null) R.string.coming_up else R.string.before_payday
            CardHeading(stringResource(title), formatPesos(upcoming.beforeTotal), "total_before", add)
            Rows(coming(upcoming.before, upcoming.goalsNow))
        }
        PaydayCard(book, upcoming, today, onPayday, onAddPayDate, onChangePayday, onPaydays, Modifier.rise(2))
        if (next != null) {
            FloatingCard(Modifier.rise(3)) {
                CardHeading(stringResource(R.string.after_payday), formatPesos(upcoming.afterTotal), "total_after")
                if (upcoming.heldAlready > 0) {
                    Text(
                        stringResource(R.string.after_held, formatPesos(upcoming.heldAlready)),
                        Modifier.padding(bottom = 4.dp).testTag("after_held"),
                        style = MaterialTheme.typography.bodySmall,
                        color = softer(),
                    )
                }
                Rows(coming(upcoming.after, upcoming.goalsAfter))
            }
        }
        if (upcoming.later.isNotEmpty()) {
            FloatingCard(Modifier.rise(4)) {
                CardHeading(stringResource(R.string.later_header))
                Rows(coming(upcoming.later, emptyList()))
            }
        }
    }

    val canLookAhead = remember(book, today) { book.canLookAhead(today) }
    if (canLookAhead) {
        WideButton(stringResource(R.string.ahead_title), onAhead, Modifier.rise(5).testTag("balance_ahead"))
    }
    RemindersCard()
}

/** The payday that comes next, and any that is late. A tap records its money. Its date is changed from here too. */
@Composable
private fun PaydayCard(
    book: Book,
    upcoming: Upcoming,
    today: LocalDate,
    onPayday: (Payday) -> Unit,
    onAddPayDate: () -> Unit,
    onChangePayday: (Payday) -> Unit,
    onPaydays: () -> Unit,
    modifier: Modifier,
) {
    val next = upcoming.payday
    val lastPay = remember(book) { book.lastPay() }
    val irregular = book.settings.paySchedule is PaySchedule.Irregular
    FloatingCard(modifier, color = LocalLook.current.hero, contentColor = Color.White) {
        val left = next?.let { ChronoUnit.DAYS.between(today, it.date).toInt() }
            ?.let { pluralStringResource(R.plurals.days, it, it) }
        CardHeading(stringResource(R.string.payday_header), left, "days_to_payday")
        upcoming.late.forEach { late ->
            val note = if (late.date == today) R.string.pay_due_today else R.string.pay_late
            PayRow(late, note, lastPay, today, "payday_late_${late.scheduled.toEpochDay()}") { onPayday(late) }
        }
        if (next == null) {
            Text(stringResource(R.string.no_pay_date), Modifier.padding(vertical = 4.dp).testTag("no_pay_date"))
        } else {
            PayRow(next, R.string.pay_counts, lastPay, today, "payday_next") { onPayday(next) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (irregular) OnHero(R.string.add_pay_date, "add_pay_date", onAddPayDate)
            if (next != null) OnHero(R.string.change_date, "change_payday") { onChangePayday(next) }
            OnHero(R.string.my_paydays, "my_paydays", onPaydays)
        }
    }
}

/** A lesser button on the dark green. */
@Composable
private fun OnHero(@StringRes text: Int, tag: String, onClick: () -> Unit) {
    TextButton(
        onClick,
        Modifier.heightIn(min = 48.dp).testTag(tag),
        colors = ButtonDefaults.textButtonColors(contentColor = Gold),
    ) { Text(stringResource(text)) }
}

/** The month with a dot for each kind of thing due on a day, and in gold the closest payday, and any whose pay is still to be confirmed. */
@Composable
private fun DueCalendar(
    days: DueDays,
    paydays: Set<LocalDate>,
    today: LocalDate,
    picked: LocalDate?,
    onMonth: (YearMonth) -> Unit,
    onDay: (LocalDate) -> Unit,
    modifier: Modifier,
) {
    val first = YearMonth.from(today)
    val resources = LocalResources.current
    val marks = days.days.values.flatten().map { it.mark }.distinct().sorted()
    val paid = paydays.any { YearMonth.from(it) == days.month }
    MonthGrid(
        days.month,
        first,
        first.plusMonths(MONTHS_AHEAD),
        onMonth,
        modifier.testTag("due_calendar"),
        foot = {
            if (marks.isNotEmpty() || paid) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(start = 10.dp, top = 8.dp, end = 10.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (paid) Key(Gold, R.string.payday_header)
                    marks.forEach { Key(it.color, it.label) }
                }
            }
        },
    ) { date, room ->
        val list = days.days[date].orEmpty()
        val isPayday = date in paydays
        val spoken = listOfNotNull(
            headingDay(resources, date, today),
            if (isPayday) stringResource(R.string.payday_header) else null,
            if (list.isEmpty()) {
                if (isPayday) null else stringResource(R.string.nothing_due)
            } else {
                list.joinToString { it.name + " " + formatPesos(it.amount) }
            },
        ).joinToString(", ")
        MonthDay(
            date,
            today,
            picked = date == picked,
            spoken = spoken,
            onClick = { onDay(date) },
            modifier = room,
            faint = date < today && list.isEmpty() && !isPayday,
            fill = Gold.takeIf { isPayday },
            onFill = OnGold.takeIf { isPayday },
        ) {
            Row(Modifier.height(7.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                list.map { it.mark }.distinct().sorted().forEach { Dot(it.color) }
            }
        }
    }
}

@Composable
private fun Dot(color: Color) = Spacer(Modifier.size(7.dp).background(color, CircleShape))

@Composable
private fun Key(color: Color, @StringRes label: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Dot(color)
        Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = softer())
    }
}

private val Coming.name: String
    get() = when (this) {
        is Coming.Pay -> due.item.name
        is Coming.Save -> goal.goal.goal.name
    }

/** What is ahead, a row each. [looks] comes from `Book.looks`. With [inDays] a row says how far off it is. */
@Composable
internal fun ComingRows(
    list: List<Coming>,
    looks: Map<Long, CategoryLook>,
    today: LocalDate,
    onDue: (Due) -> Unit,
    onGoalDue: (GoalDue) -> Unit,
    inDays: Boolean = false,
) {
    if (list.isEmpty()) Text(stringResource(R.string.nothing_due), Modifier.padding(bottom = 8.dp))
    val resources = LocalResources.current
    list.forEach { coming ->
        val days = ChronoUnit.DAYS.between(today, coming.date).toInt()
        val goal = (coming as? Coming.Save)?.goal
        val late = days < 0 && goal == null
        val notes = listOfNotNull(
            if (goal != null) resources.getString(R.string.goal_due_row) else null,
            when {
                // A share of a payday gone by is not overdue: it is only not set aside yet.
                days < 0 -> if (goal == null) resources.getString(R.string.due_overdue) else null
                days == 0 -> resources.getString(R.string.due_today)
                days == 1 -> resources.getString(R.string.due_tomorrow)
                inDays -> resources.getQuantityString(R.plurals.in_days, days, days)
                else -> null
            },
        )
        val (look, tag) = when (coming) {
            is Coming.Save -> goalLook(coming.name) to "goal_due_${coming.goal.goal.goal.id}"
            is Coming.Pay -> {
                val item = coming.due.item
                val look = when (coming.mark) {
                    Mark.CARD -> CardLook
                    Mark.REPAYMENT -> IOweLook
                    else -> item.categoryId?.let { looks[it] } ?: CategoryLook.OTHER
                }
                look to "due_${item.id}_${coming.date.toEpochDay()}"
            }
        }
        ItemRow(
            name = coming.name,
            note = notes.joinToString(" · "),
            // Money set aside stays where it is, so it has no minus.
            amount = formatPesos(if (goal == null) -coming.amount else coming.amount),
            onClick = { if (coming is Coming.Pay) onDue(coming.due) else if (goal != null) onGoalDue(goal) },
            modifier = Modifier.testTag(tag),
            noteColor = if (late) MaterialTheme.colorScheme.error else softer(),
        ) { DateTile(coming.date, today, look.tile(), look.onTile()) }
    }
}

@Composable
internal fun PayRow(
    payday: Payday,
    @StringRes note: Int,
    amount: Long?,
    today: LocalDate,
    tag: String,
    onClick: () -> Unit,
) {
    ItemRow(
        name = stringResource(R.string.sweldo),
        note = stringResource(note),
        amount = amount?.let { "+" + formatPesos(it) }.orEmpty(),
        onClick = onClick,
        modifier = Modifier.testTag(tag),
    ) { DateTile(payday.date, today, Gold, OnGold) }
}
