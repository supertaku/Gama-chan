package com.supertaku.gamachan.statistics

import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.SpendingView
import com.supertaku.gamachan.engine.SystemAccounts
import java.time.LocalDate
import java.time.YearMonth

// Plain rules for Statistics: nothing here saves anything, and nothing here knows about screens.
// Spending is in the monthly view, as in Budgets: an installment counts its share each month and a refund is
// taken off the month it came back. Balance corrections are not spending.

/** How many months the small chart compares. */
internal const val MONTHS_COMPARED = 6

/** What one category came to in a month. Below zero when more came back than was spent. */
data class CategorySpending(val category: Account, val spent: Long)

data class MonthTotal(val month: YearMonth, val spent: Long, val income: Long)

data class Statistics(
    val month: YearMonth,
    /** The most spent first. One that came to nothing is left out. */
    val categories: List<CategorySpending>,
    val spent: Long,
    /** Money received, such as pay. Refunds are not here: they are taken off spending. */
    val income: Long,
    /** Up to [MONTHS_COMPARED] months ending with [month], the oldest first. */
    val months: List<MonthTotal>,
    /** The months that can be looked at, from the first with records to this one. */
    val first: YearMonth,
    val last: YearMonth,
)

/** Every expense category, hidden ones too, and the app's own for fees and interest. */
internal fun Book.spendingCategories(): List<Account> =
    accounts.filter { it.kind == AccountKind.EXPENSE }.map { Account(it.id, it.kind) } +
        SystemAccounts.FEES + SystemAccounts.INTEREST

/** Everything spent in [month]. It is the categories added up, without what corrections found missing. */
internal fun Book.spentIn(month: YearMonth): Long =
    ledger.spending(month, SpendingView.MONTHLY_SHARE) -
        ledger.spending(month, SpendingView.MONTHLY_SHARE, SystemAccounts.UNTRACKED_SPENDING)

private fun Book.incomeIn(month: YearMonth): Long =
    entries.filter { YearMonth.from(it.transaction.date) == month }.income()

/** All money received in these entries. */
internal fun List<Entry>.income(): Long = -flatMap { it.transaction.postings }
    .filter { it.account.kind == AccountKind.INCOME }
    .sumOf { it.amount }

/** The first month with anything in it, or this one. A running installment may have shares from before. */
internal fun Book.firstMonth(today: LocalDate): YearMonth {
    val months = entries.map { entry ->
        val date = entry.transaction.date
        val event = entry.transaction.event
        val recorded = YearMonth.from(date)
        if (event is Event.Installment) minOf(recorded, event.firstShareMonth(date)) else recorded
    }
    val since = listOfNotNull(settings.recordsSince?.let(YearMonth::from), months.minOrNull(), YearMonth.from(today))
    return since.min()
}

/** The figures for [month], which is kept between the first month with records and the one [today] is in. */
fun Book.statistics(month: YearMonth, today: LocalDate): Statistics {
    val first = firstMonth(today)
    val last = YearMonth.from(today)
    val shown = month.coerceIn(first, last)

    val categories = spendingCategories()
        .map { CategorySpending(it, ledger.spending(shown, SpendingView.MONTHLY_SHARE, it)) }
        .filter { it.spent != 0L }
        .sortedByDescending { it.spent }
    val months = (MONTHS_COMPARED - 1 downTo 0)
        .map { shown.minusMonths(it.toLong()) }
        .filter { it >= first }
        .map { MonthTotal(it, spentIn(it), incomeIn(it)) }

    return Statistics(
        month = shown,
        categories = categories,
        spent = spentIn(shown),
        income = incomeIn(shown),
        months = months,
        first = first,
        last = last,
    )
}
