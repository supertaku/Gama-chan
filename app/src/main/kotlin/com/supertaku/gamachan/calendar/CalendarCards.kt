package com.supertaku.gamachan.calendar

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ahead.canLookAhead
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.history.EntryRow
import com.supertaku.gamachan.history.SpendingChart
import com.supertaku.gamachan.history.accountNames
import com.supertaku.gamachan.history.dayMoney
import com.supertaku.gamachan.history.describe
import com.supertaku.gamachan.history.monthDays
import com.supertaku.gamachan.history.signed
import com.supertaku.gamachan.plan.Coming
import com.supertaku.gamachan.plan.ComingRows
import com.supertaku.gamachan.plan.PayRow
import com.supertaku.gamachan.plan.RemindersCard
import com.supertaku.gamachan.plan.Settled
import com.supertaku.gamachan.plan.Upcoming
import com.supertaku.gamachan.plan.coming
import com.supertaku.gamachan.plan.expectedPay
import com.supertaku.gamachan.plan.settled
import com.supertaku.gamachan.plan.upcoming
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.DateTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.HeadingAdd
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.Movement
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.headingDay
import com.supertaku.gamachan.ui.leather
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.looks
import com.supertaku.gamachan.ui.monthName
import com.supertaku.gamachan.ui.onTile
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.sewnAround
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.Gold
import com.supertaku.gamachan.ui.theme.LocalLook
import com.supertaku.gamachan.ui.theme.OnGold
import com.supertaku.gamachan.ui.tile
import com.supertaku.gamachan.ui.wholePesos
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// What stands under the calendar: one day, or the whole month.

@Composable
private fun DueRows(list: List<Coming>, book: Book, today: LocalDate, actions: CalendarActions) =
    ComingRows(list, remember(book) { book.looks() }, today, actions.onDue, actions.onGoalDue, book = book)

/** Everything on the day picked: pay, what is still due, and what was recorded. */
@Composable
internal fun DayCard(date: LocalDate, day: CalendarDay, book: Book, today: LocalDate, actions: CalendarActions) {
    val resources = LocalResources.current
    val names = remember(book, resources) { accountNames(resources, book.accounts, book.settings.names) }
    val looks = remember(book) { book.looks() }
    val settled = remember(book) { book.settled() }
    // A bill is added for a day to come. What was paid before is an entry.
    val add = HeadingAdd(stringResource(R.string.add_bill), "add_planned") { actions.onAddBill(date) }.takeIf { date >= today }
    // Nothing is added up with things still due among them: some are only set aside.
    val total = if (day.ahead.isEmpty()) remember(day) { dayMoney(day.done) }?.signed() else null
    // Pay that was recorded on its own day is there as an entry already.
    val pays = day.pays.filter { it.entry == null || it.entry.transaction.date != date }

    FloatingCard(Modifier.testTag("picked_day")) {
        CardHeading(headingDay(resources, date, today), total, "picked_total", add)
        if (pays.isEmpty() && day.ahead.isEmpty() && day.done.isEmpty() && day.already.isEmpty()) {
            Text(
                stringResource(if (date > today) R.string.nothing_due else R.string.calendar_empty_day),
                Modifier.padding(bottom = 8.dp),
            )
        }
        pays.forEach { PayLine(it, book, today, "payday_day", actions) }
        if (day.ahead.isNotEmpty()) DueRows(day.ahead, book, today, actions)
        day.already.forEach { DoneRow(it, book, today, actions) }
        day.done.forEach { entry ->
            key(entry.transaction.id) {
                val done = settled[entry.transaction.id]
                val words = describe(resources, entry, names, today)
                val paid = stringResource(if (done is Settled.Pay) R.string.calendar_arrived else R.string.calendar_paid)
                EntryRow(
                    entry,
                    if (done == null) words else words.copy(detail = listOf(paid, words.detail).filter { it.isNotEmpty() }.joinToString(" · ")),
                    looks,
                ) { if (done == null) actions.onOpen(entry) else actions.onSettled(entry) }
            }
        }
    }
}

/** One payday, and how it stands. One that has come is confirmed from here, and one far off only has its date changed. */
@Composable
private fun PayLine(pay: PayOn, book: Book, today: LocalDate, tag: String, actions: CalendarActions) {
    val next = remember(book, today) { book.upcoming(today).payday }
    val entry = pay.entry
    val note = when {
        entry != null -> stringResource(R.string.calendar_arrived_on, shortDay(entry.transaction.date, today))
        pay.state == PayState.WAITING -> stringResource(if (pay.payday.date == today) R.string.pay_due_today else R.string.pay_late)
        pay.payday == next -> stringResource(R.string.pay_counts)
        else -> stringResource(R.string.pay_expected_only)
    }
    PayRow(pay.payday, note, pay.amount, today, tag) {
        when {
            entry != null -> actions.onSettled(entry)
            pay.state == PayState.WAITING || pay.payday == next -> actions.onPayday(pay.payday)
            else -> actions.onChangePayday(pay.payday)
        }
    }
}

/** The current month: what is due around the next payday, and what is dealt with. */
@Composable
internal fun AroundPayday(book: Book, shown: CalendarMonth, today: LocalDate, actions: CalendarActions) {
    val upcoming = remember(book, today) { book.upcoming(today) }
    val next = upcoming.payday
    val add = HeadingAdd(stringResource(R.string.add_bill), "add_planned") { actions.onAddBill(null) }

    FloatingCard(Modifier.rise(1)) {
        val title = if (next == null) R.string.coming_up else R.string.before_payday
        CardHeading(stringResource(title), formatPesos(upcoming.beforeTotal), "total_before", add)
        DueRows(coming(upcoming.before, upcoming.goalsNow), book, today, actions)
    }
    PaydayCard(book, upcoming, today, actions, Modifier.rise(2))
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
            DueRows(coming(upcoming.after, upcoming.goalsAfter), book, today, actions)
        }
    }
    if (upcoming.later.isNotEmpty()) {
        FloatingCard(Modifier.rise(4)) {
            CardHeading(stringResource(R.string.later_header))
            DueRows(coming(upcoming.later, emptyList()), book, today, actions)
        }
    }
    DoneCard(book, shown, today, actions, Modifier.rise(5))
    val canLookAhead = remember(book, today) { book.canLookAhead(today) }
    if (canLookAhead) {
        WideButton(stringResource(R.string.ahead_title), actions.onAhead, Modifier.rise(6).testTag("balance_ahead"))
    }
    RemindersCard()
}

/** The bills paid and the pay that arrived this month, so that a mistake can be taken back. */
@Composable
private fun DoneCard(book: Book, shown: CalendarMonth, today: LocalDate, actions: CalendarActions, modifier: Modifier) {
    if (shown.settled.isEmpty()) return
    FloatingCard(modifier.testTag("calendar_done")) {
        CardHeading(stringResource(R.string.calendar_done))
        shown.settled.forEach { DoneRow(it, book, today, actions) }
    }
}

/** One bill that was paid, or pay that arrived. */
@Composable
private fun DoneRow(done: Settled, book: Book, today: LocalDate, actions: CalendarActions) {
    @Composable
    fun billTile(item: PlannedRow) {
        val look = book.accounts.find { it.id == item.categoryId }?.look ?: CategoryLook.BILLS
        DateTile(done.shownOn, today, look.tile(), look.onTile())
    }
    when (done) {
        is Settled.Pay -> ItemRow(
            name = stringResource(R.string.sweldo),
            note = stringResource(R.string.calendar_arrived),
            amount = "+" + formatPesos(done.amount),
            onClick = { actions.onSettled(done.entry) },
            modifier = Modifier.testTag("settled_${done.entry.transaction.id}"),
        ) { DateTile(done.shownOn, today, Gold, OnGold) }
        is Settled.Bill -> ItemRow(
            name = done.name,
            note = stringResource(R.string.calendar_paid),
            amount = formatPesos(-done.amount),
            onClick = { actions.onSettled(done.entry) },
            modifier = Modifier.testTag("settled_${done.entry.transaction.id}"),
        ) { billTile(done.item) }
        // Nothing left an account for it, so there is no minus.
        is Settled.Already -> ItemRow(
            name = done.item.name,
            note = stringResource(R.string.bill_already),
            amount = formatPesos(done.amount),
            onClick = { actions.onAlready(done.bill) },
            modifier = Modifier.testTag("already_${done.bill.plannedId}_${done.bill.due}"),
        ) { billTile(done.item) }
    }
}

/** How round the large shape of the theme is. */
private val PAYDAY_CORNER = 26.dp

/** The payday that comes next, and any that is late. A tap records its money. Its date is changed from here too. */
@Composable
private fun PaydayCard(book: Book, upcoming: Upcoming, today: LocalDate, actions: CalendarActions, modifier: Modifier) {
    val next = upcoming.payday
    val usual = remember(book) { book.expectedPay() }
    val irregular = book.settings.paySchedule is PaySchedule.Irregular
    val hero = LocalLook.current.hero
    FloatingCard(
        modifier,
        color = hero,
        contentColor = Color.White,
        material = Modifier.clip(MaterialTheme.shapes.large).leather(hero).sewnAround(Gold, PAYDAY_CORNER),
    ) {
        val left = next?.let { ChronoUnit.DAYS.between(today, it.date).toInt() }
            ?.let { pluralStringResource(R.plurals.days, it, it) }
        CardHeading(stringResource(R.string.payday_header), left, "days_to_payday")
        upcoming.late.forEach { late ->
            val note = stringResource(if (late.date == today) R.string.pay_due_today else R.string.pay_late)
            PayRow(late, note, usual, today, "payday_late_${late.scheduled.toEpochDay()}") { actions.onPayday(late) }
        }
        if (next == null) {
            Text(stringResource(R.string.no_pay_date), Modifier.padding(vertical = 4.dp).testTag("no_pay_date"))
        } else {
            PayRow(next, stringResource(R.string.pay_counts), usual, today, "payday_next") { actions.onPayday(next) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (irregular) OnHero(R.string.add_pay_date, "add_pay_date", actions.onAddPayDate)
            if (next != null) OnHero(R.string.change_date, "change_payday") { actions.onChangePayday(next) }
            OnHero(R.string.my_paydays, "my_paydays", actions.onPaydays)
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

/** A month to come: what it should leave for spending, and everything that is due in it. */
@Composable
internal fun MonthToCome(book: Book, shown: CalendarMonth, today: LocalDate, actions: CalendarActions) {
    val guess = remember(shown) { shown.guess() }
    val left = guess.left
    FloatingCard(Modifier.rise(1).testTag("month_guess")) {
        CardHeading(monthName(shown.month), stringResource(R.string.ahead_guess))
        val pay = guess.pay
        if (pay != null) Movement(stringResource(R.string.month_pay), "+" + formatPesos(pay))
        Movement(stringResource(R.string.month_to_pay), formatPesos(-guess.toPay))
        if (guess.toSave > 0) Movement(stringResource(R.string.month_to_save), formatPesos(guess.toSave))
        if (left != null) {
            Text(
                if (left < 0) {
                    stringResource(R.string.month_short, formatPesos(wholePesos(-left)))
                } else {
                    stringResource(R.string.month_left, formatPesos(wholePesos(left)))
                },
                Modifier.padding(top = 6.dp).testTag("month_left"),
                style = MaterialTheme.typography.titleMedium,
                color = if (left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            stringResource(if (left == null) R.string.month_no_pay else R.string.month_note),
            Modifier.padding(top = 4.dp, bottom = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            color = softer(),
        )
        if (left == null) {
            TextButton(actions.onPaydays, Modifier.heightIn(min = 48.dp).testTag("month_add_pay")) {
                Text(stringResource(R.string.my_paydays))
            }
        }
    }
    FloatingCard(Modifier.rise(2)) {
        CardHeading(
            stringResource(R.string.month_all),
            add = HeadingAdd(stringResource(R.string.add_bill), "add_planned") { actions.onAddBill(shown.month.atDay(1)) },
        )
        val dates = shown.days.toSortedMap().filterValues { it.ahead.isNotEmpty() || it.pays.isNotEmpty() }
        if (dates.isEmpty()) Text(stringResource(R.string.nothing_due), Modifier.padding(bottom = 8.dp))
        dates.values.forEach { day ->
            day.pays.forEach { PayLine(it, book, today, "payday_${it.payday.scheduled.toEpochDay()}", actions) }
            if (day.ahead.isNotEmpty()) DueRows(day.ahead, book, today, actions)
        }
    }
}

/** A month that is over: what was spent, anything left open, and what was paid. */
@Composable
internal fun MonthGone(book: Book, shown: CalendarMonth, today: LocalDate, actions: CalendarActions) {
    val spending = remember(book, shown.month) { monthDays(book.done, shown.month) }
    if (spending.entries.isEmpty() && shown.ahead.isEmpty()) {
        FloatingCard(Modifier.rise(1)) { Text(stringResource(R.string.calendar_nothing), Modifier.padding(bottom = 8.dp)) }
        return
    }
    if (spending.entries.keys.any { spending.spent(it) != 0L }) {
        SpendingChart(spending, today, marked = null, filtered = false, Modifier.rise(1))
    }
    if (shown.ahead.isNotEmpty()) {
        FloatingCard(Modifier.rise(2)) {
            CardHeading(stringResource(R.string.calendar_open))
            DueRows(shown.ahead, book, today, actions)
        }
    }
    DoneCard(book, shown, today, actions, Modifier.rise(3))
}
