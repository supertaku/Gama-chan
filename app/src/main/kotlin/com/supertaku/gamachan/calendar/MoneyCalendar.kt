package com.supertaku.gamachan.calendar

import androidx.annotation.StringRes
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Payday
import com.supertaku.gamachan.history.spentOn
import com.supertaku.gamachan.plan.Coming
import com.supertaku.gamachan.plan.Mark
import com.supertaku.gamachan.plan.Settled
import com.supertaku.gamachan.plan.alreadyPaid
import com.supertaku.gamachan.plan.dueDays
import com.supertaku.gamachan.plan.expectedPay
import com.supertaku.gamachan.plan.latePaydays
import com.supertaku.gamachan.plan.mark
import com.supertaku.gamachan.plan.paydays
import com.supertaku.gamachan.plan.settled
import java.io.Serializable
import java.time.LocalDate
import java.time.YearMonth

// Plain rules for the calendar: what happened on each day and what is still to come. Nothing here saves anything.

/** The two sides of the Calendar tab. */
enum class CalendarPart(@StringRes val label: Int) {
    CALENDAR(R.string.tab_calendar),
    TRANSACTIONS(R.string.calendar_transactions),
}

/** How the Calendar tab is shown, kept while the app is open. */
data class CalendarView(
    val part: CalendarPart = CalendarPart.CALENDAR,
    /** The month shown, such as "2027-01". Null for the current one. */
    val month: String? = null,
    /** The day picked in it, as days since 1970-01-01, or null for the whole month. */
    val day: Long? = null,
) : Serializable {
    fun shownMonth(today: LocalDate): YearMonth = month?.let(YearMonth::parse) ?: YearMonth.from(today)

    val shownDay: LocalDate? get() = day?.let(LocalDate::ofEpochDay)

    /** With [date] picked. A second tap goes back to the whole month. */
    fun tapped(date: LocalDate): CalendarView = copy(day = date.toEpochDay().takeIf { it != day })
}

/** How a payday stands. Only pay that arrived is money the owner has. */
enum class PayState { ARRIVED, WAITING, EXPECTED }

/** A payday with what it brought, or is expected to bring. Null when that is not known. */
data class PayOn(
    val payday: Payday,
    val state: PayState,
    val amount: Long?,
    /** What was recorded when it arrived. */
    val entry: Entry? = null,
)

/** What one day has: what was recorded, what is still to pay or set aside, and pay. */
data class CalendarDay(
    val done: List<Entry> = emptyList(),
    val ahead: List<Coming> = emptyList(),
    val pays: List<PayOn> = emptyList(),
    /** What was paid on this day, a kind each. */
    val paid: List<Mark> = emptyList(),
    /** What was due on this day and is already paid, with no entry of its own. */
    val already: List<Settled.Already> = emptyList(),
) {
    val spent: Long get() = spentOn(done)
}

data class CalendarMonth(
    val month: YearMonth,
    val days: Map<LocalDate, CalendarDay>,
    /** The bills paid and the pay that arrived this month, the latest first. */
    val settled: List<Settled>,
) {
    val ahead: List<Coming> get() = days.toSortedMap().values.flatMap { it.ahead }
    val pays: List<PayOn> get() = days.toSortedMap().values.flatMap { it.pays }
}

/** Everything known of [month]. Past days show what happened, and days to come what is planned. */
fun Book.calendarMonth(month: YearMonth, today: LocalDate): CalendarMonth {
    val settled = settled()
    val entries = done.filter { YearMonth.from(it.transaction.date) == month }.groupBy { it.transaction.date }
    val ahead = dueDays(month, today).days
    val pays = paydaysIn(month, today, settled).groupBy { it.payday.date }
    val already = alreadyPaid().filter { YearMonth.from(it.date) == month }.groupBy { it.date }
    val days = (entries.keys + ahead.keys + pays.keys + already.keys).associateWith { date ->
        val made = entries[date].orEmpty()
        val closed = already[date].orEmpty()
        CalendarDay(
            done = made,
            ahead = ahead[date].orEmpty(),
            pays = pays[date].orEmpty(),
            paid = (made.mapNotNull { paidMark(it, settled) } + closed.map { it.item.mark }).distinct().sorted(),
            already = closed,
        )
    }
    val dealt = settled.values.filter { YearMonth.from(it.shownOn) == month && it.shownOn <= today }
    // One already paid may be due on a day still to come.
    return CalendarMonth(
        month,
        days,
        (dealt + already.values.flatten())
            .sortedWith(compareByDescending<Settled> { it.shownOn }.thenByDescending { it.entry?.transaction?.id ?: 0L }),
    )
}

private fun paidMark(entry: Entry, settled: Map<Long, Settled>): Mark? {
    val bill = settled[entry.transaction.id] as? Settled.Bill
    return bill?.item?.mark ?: Mark.CARD.takeIf { entry.transaction.event is Event.CardPayment }
}

private fun Book.paydaysIn(month: YearMonth, today: LocalDate, settled: Map<Long, Settled>): List<PayOn> {
    val arrived = settled.values.filterIsInstance<Settled.Pay>().associateBy { it.scheduled }
    val late = latePaydays(today).map { it.scheduled }.toSet()
    val usual = expectedPay()
    return paydays().between(month.atDay(1), month.atEndOfMonth()).mapNotNull { payday ->
        val pay = arrived[payday.scheduled]
        when {
            pay != null -> PayOn(payday, PayState.ARRIVED, pay.amount, pay.entry)
            payday.scheduled in late -> PayOn(payday, PayState.WAITING, usual)
            payday.date > today -> PayOn(payday, PayState.EXPECTED, usual)
            // From before the records started, or too long ago to ask about.
            else -> null
        }
    }
}

/** What a month to come should leave for spending, if all goes as planned. */
data class MonthGuess(
    /** Null when it is not known what a payday brings. */
    val pay: Long?,
    val toPay: Long,
    val toSave: Long,
) {
    /** In whole pesos, as it is a guess. Below zero when the month needs more than its pay. */
    val left: Long? get() = pay?.let { Math.floorDiv(it - toPay - toSave, PESO) * PESO }
}

private const val PESO = 100L

fun CalendarMonth.guess(): MonthGuess {
    val expected = pays.filter { it.state == PayState.EXPECTED }
    val pay = if (expected.isEmpty() || expected.any { it.amount == null }) null else expected.sumOf { it.amount ?: 0L }
    val (save, due) = ahead.partition { it is Coming.Save }
    return MonthGuess(pay, due.sumOf { it.amount }, save.sumOf { it.amount })
}
