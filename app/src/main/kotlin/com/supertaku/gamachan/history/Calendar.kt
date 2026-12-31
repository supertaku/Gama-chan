package com.supertaku.gamachan.history

import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.SystemAccounts
import java.io.Serializable
import java.time.LocalDate
import java.time.YearMonth

// Plain rules for the month calendar and its chart. Spending here is by the day it was bought, as the entries
// of that day show it: an installment counts in full then. Statistics and Budgets count its monthly share.

/** How History is shown, kept while the app is open. */
data class HistoryView(
    val calendar: Boolean = false,
    /** The month the calendar shows, such as "2027-01". Null for the current one. */
    val month: String? = null,
    /** The day picked in it, as days since 1970-01-01. Null for none, or today in the current month. */
    val day: Long? = null,
) : Serializable {

    fun shownMonth(today: LocalDate): YearMonth = month?.let(YearMonth::parse) ?: YearMonth.from(today)

    /** The day whose entries are listed under the calendar, or null before one is picked. */
    fun shownDay(today: LocalDate): LocalDate? {
        val shown = shownMonth(today)
        val picked = day?.let(LocalDate::ofEpochDay)?.takeIf { YearMonth.from(it) == shown }
        return picked ?: today.takeIf { YearMonth.from(it) == shown }
    }
}

/**
 * What these entries spent: everything put on an expense category, fees and interest too, with refunds taken
 * off. Not transfers, loans or card payments, which put nothing there, and not balance corrections. Below
 * zero when more came back than was spent.
 */
fun spentOn(entries: List<Entry>): Long = entries
    .flatMap { it.transaction.postings }
    .filter { it.account.isSpending }
    .sumOf { it.amount }

/** Whether what is put here was spent. A balance correction has an account of its own. */
internal val Account.isSpending: Boolean
    get() = kind == AccountKind.EXPENSE && this != SystemAccounts.UNTRACKED_SPENDING

/** The days of one month that have entries, and what each spent. */
data class MonthDays(
    val month: YearMonth,
    val entries: Map<LocalDate, List<Entry>>,
) {
    fun spent(day: LocalDate): Long = entries[day]?.let(::spentOn) ?: 0L

    /** The whole month. */
    val total: Long get() = entries.values.sumOf(::spentOn)
}

/** [entries] are the ones to show, so a search or filter narrows the calendar too. */
fun monthDays(entries: List<Entry>, month: YearMonth): MonthDays = MonthDays(
    month,
    entries.filter { YearMonth.from(it.transaction.date) == month }.groupBy { it.transaction.date },
)

/**
 * The month as weeks of seven days from Sunday, with null where a week has days of another month.
 */
fun weeksOf(month: YearMonth): List<List<LocalDate?>> {
    // Monday is 1 and Sunday 7, so a month starting on Sunday has no blank days before it.
    val before = month.atDay(1).dayOfWeek.value % 7
    val days = List<LocalDate?>(before) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    return days.chunked(7).map { week -> week + List<LocalDate?>(7 - week.size) { null } }
}

/** The days the chart draws: the whole month, or up to today in the current one. */
fun chartDays(month: YearMonth, today: LocalDate): List<LocalDate> {
    val last = if (month == YearMonth.from(today)) today.dayOfMonth else month.lengthOfMonth()
    return (1..last).map { month.atDay(it) }
}
