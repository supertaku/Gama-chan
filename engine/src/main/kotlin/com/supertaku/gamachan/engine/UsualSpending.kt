package com.supertaku.gamachan.engine

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Usual flexible spending a day, rounded up so it is never understated.
 * Null until there are two full days of records.
 */
fun Ledger.usualDailySpending(budget: Budget, today: LocalDate): Long? =
    usual(budget, today)?.let { (it.total + it.divisor - 1) / it.divisor }

/**
 * The day safe to spend runs out at the usual rate. Null when it is hidden: under 14 days of records,
 * no usual spending, or no money that is safe to spend (short, or no payday ahead).
 */
fun Ledger.lastsUntil(budget: Budget, today: LocalDate): LocalDate? {
    val usual = usual(budget, today) ?: return null
    if (usual.daysOfRecords < 14 || usual.total == 0L) return null
    val safe = safeToSpend(budget, today) as? SafeToSpend.Enough ?: return null
    // Worked out from the total, so rounding the daily figure cannot move the date.
    return today.plusDays(Math.multiplyExact(safe.amount, usual.divisor) / usual.total)
}

private data class Usual(val total: Long, val divisor: Long, val daysOfRecords: Long)

// The 28 days ending yesterday (fewer if the records are newer), without the single highest day.
private fun Ledger.usual(budget: Budget, today: LocalDate): Usual? {
    val since = budget.recordsSince ?: transactions.minOfOrNull { it.date } ?: return null
    val daysOfRecords = ChronoUnit.DAYS.between(since, today)
    val window = minOf(daysOfRecords, 28)
    if (window < 2) return null

    val commitmentPayments = budget.commitments.mapNotNull { it.confirmedAs }.toSet()
    // Only days with transactions are listed. The others count as zero through the divisor.
    val days = transactions
        .filter { it.date >= today.minusDays(window) && it.date < today && it.id !in commitmentPayments }
        .groupBy { it.date }
        .values
        // A refund lowers its day, but not below nothing.
        .map { day -> maxOf(0L, day.map { it.flexibleSpending(budget.fixedCategories) }.total()) }
    val total = days.total() - (days.maxOrNull() ?: 0L)
    return Usual(total, window - 1, daysOfRecords)
}

private fun Transaction.flexibleSpending(fixedCategories: Set<Account>): Long = when (event) {
    // Installments and the cost of debt are not flexible. Giving up a loan spends nothing new.
    is Event.InstallmentPurchase,
    is Event.Repay,
    is Event.CardCharge,
    is Event.GiveUpLoan,
    -> 0L
    else -> postings
        .filter { it.account.kind == AccountKind.EXPENSE && it.account !in fixedCategories }
        .map { it.amount }.total()
}
