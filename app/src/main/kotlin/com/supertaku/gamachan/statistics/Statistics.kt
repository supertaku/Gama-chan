package com.supertaku.gamachan.statistics

import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.data.isRandom
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.SpendingView
import com.supertaku.gamachan.engine.SystemAccounts
import com.supertaku.gamachan.ui.capitalized
import java.time.LocalDate
import java.time.YearMonth

// Plain rules for Statistics: nothing here saves anything, and nothing here knows about screens.
// Spending is in the monthly view, as in Budgets: an installment counts its share each month and a refund is
// taken off the month it came back. Balance corrections are not spending.

/** How many months the small chart compares. */
internal const val MONTHS_COMPARED = 6

/**
 * What one category came to in a month. Below zero when more came back than was spent. [before] is what it came to in
 * the month before, by the same day while this month still goes on, or null when there is nothing to compare with.
 */
data class CategorySpending(val category: Account, val spent: Long, val before: Long? = null)

/** What was bought under one name. */
data class ItemSpending(val item: String, val times: Int, val spent: Long)

/** Money received from one place. [category] is for its picture, and [name] is there when it is not that of the category. */
data class IncomeFrom(val category: Account, val name: String?, val amount: Long)

/** All that was spent from the first of a month up to each of its days. */
data class MonthLine(val month: YearMonth, val days: List<Long>) {
    /** Up to [day], counted from 1. A shorter month stays at its last day. */
    fun by(day: Int): Long = days.getOrNull(day - 1) ?: days.lastOrNull() ?: 0L
}

data class MonthTotal(val month: YearMonth, val spent: Long, val income: Long)

data class Statistics(
    val month: YearMonth,
    /** The most spent first. One that came to nothing is left out. */
    val categories: List<CategorySpending>,
    /** Up to today while the month goes on. */
    val line: MonthLine,
    /** The month before, all of it. Null unless there are records for the whole of it. */
    val before: MonthLine?,
    /** What was bought in Random, the most spent first. */
    val inRandom: List<ItemSpending>,
    val sources: List<IncomeFrom>,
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

// Every bit of spending in [month] with its day. An installment counts on the day it was bought, in each of its months.
private fun Book.spendingByDay(month: YearMonth): List<Triple<Int, Account, Long>> = entries.flatMap { entry ->
    val date = entry.transaction.date
    val event = entry.transaction.event
    if (event is Event.Installment) {
        listOf(Triple(minOf(date.dayOfMonth, month.lengthOfMonth()), event.category, event.shareIn(month, date)))
    } else if (YearMonth.from(date) == month) {
        entry.transaction.postings
            .filter { it.account.kind == AccountKind.EXPENSE && it.account != SystemAccounts.UNTRACKED_SPENDING }
            .map { Triple(date.dayOfMonth, it.account, it.amount) }
    } else {
        emptyList()
    }
}.filter { it.third != 0L }

private fun lineOf(month: YearMonth, spending: List<Triple<Int, Account, Long>>, last: Int): MonthLine {
    var sum = 0L
    val each = spending.groupBy { it.first }.mapValues { (_, all) -> all.sumOf { it.third } }
    return MonthLine(month, (1..last).map { day -> (sum + (each[day] ?: 0L)).also { sum = it } })
}

/** What was bought in [categoryId] in [month], by what it was called. One without a name has an empty one. */
private fun Book.itemsIn(categoryId: Long, month: YearMonth): List<ItemSpending> = entries
    .filter { YearMonth.from(it.transaction.date) == month }
    .mapNotNull { entry ->
        val spent = entry.transaction.postings.filter { it.account.id == categoryId }.sumOf { it.amount }
        if (spent == 0L) null else entry.note.trim().capitalized() to spent
    }
    .groupBy { it.first.lowercase() }
    .values.map { same -> ItemSpending(same.last().first, same.size, same.sumOf { it.second }) }
    .sortedByDescending { it.spent }

/** Pay by its category, and what has none of its own by what it was called. */
private fun Book.incomeBySource(month: YearMonth): List<IncomeFrom> = entries
    .filter { YearMonth.from(it.transaction.date) == month }
    .flatMap { entry ->
        entry.transaction.postings.filter { it.account.kind == AccountKind.INCOME }.map { posting ->
            val plain = accounts.find { it.id == posting.account.id }.let { it == null || it.isRandom || it.isStarter("Random income") }
            IncomeFrom(posting.account, entry.note.trim().capitalized().takeIf { plain && it.isNotEmpty() }, -posting.amount)
        }
    }
    .groupBy { it.category to it.name?.lowercase() }
    .values.map { same -> same.last().copy(amount = same.sumOf { it.amount }) }
    .filter { it.amount > 0 }
    .sortedByDescending { it.amount }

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

    // A month that records began in the middle of would look like one with little spending.
    val whole = (settings.recordsSince ?: first.atDay(1)) <= shown.minusMonths(1).atDay(1)
    val day = if (shown == last) today.dayOfMonth else shown.lengthOfMonth()
    val old = if (whole && shown > first) spendingByDay(shown.minusMonths(1)) else null
    val upTo = old?.filter { shown != last || it.first <= day }?.groupBy { it.second.id }?.mapValues { (_, all) -> all.sumOf { it.third } }
    val categories = spendingCategories()
        .map { CategorySpending(it, ledger.spending(shown, SpendingView.MONTHLY_SHARE, it), upTo?.let { all -> all[it.id] ?: 0L }) }
        .filter { it.spent != 0L }
        .sortedByDescending { it.spent }
    val months = (MONTHS_COMPARED - 1 downTo 0)
        .map { shown.minusMonths(it.toLong()) }
        .filter { it >= first }
        .map { MonthTotal(it, spentIn(it), incomeIn(it)) }

    return Statistics(
        month = shown,
        categories = categories,
        line = lineOf(shown, spendingByDay(shown).filter { it.first <= day }, day),
        before = old?.let { lineOf(shown.minusMonths(1), it, shown.minusMonths(1).lengthOfMonth()) },
        inRandom = accounts.filter { it.kind == AccountKind.EXPENSE && it.isRandom }.flatMap { itemsIn(it.id, shown) },
        sources = incomeBySource(shown),
        spent = spentIn(shown),
        income = incomeIn(shown),
        months = months,
        first = first,
        last = last,
    )
}
