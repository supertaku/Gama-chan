package com.supertaku.gamachan.engine

import java.time.LocalDate
import java.time.YearMonth

/** The next day a card due on [dueDay] of the month is due: [today] or later. */
fun nextDueDate(dueDay: Int, today: LocalDate): LocalDate {
    val month = YearMonth.from(today)
    val date = month.dayOrLast(dueDay)
    return if (date >= today) date else month.plusMonths(1).dayOrLast(dueDay)
}

// A month without the day means its last day.
private fun YearMonth.dayOrLast(day: Int): LocalDate = atDay(minOf(day, lengthOfMonth()))

/**
 * What has to be paid on [card] by [by]: normal purchases in full and the installment shares overdue or due
 * by then, less what has been paid. Never below zero. A card with no [dueDay] is due on the 1st.
 */
fun Ledger.cardDue(card: Account, dueDay: Int?, today: LocalDate, by: LocalDate): Long =
    dueOnCard(transactions.filter { it.date <= today }, card, dueDay ?: 1, today, by)

// Safe to spend and the amount due both come from here, so that they cannot drift apart.
internal fun dueOnCard(
    soFar: List<Transaction>,
    card: Account,
    dueDay: Int,
    today: LocalDate,
    by: LocalDate,
): Long {
    val owed = -soFar.flatMap { it.postings }.filter { it.account == card }.map { it.amount }.total()
    val notDue = soFar.map { transaction ->
        val event = transaction.event
        if (event is Event.Installment && event.card == card) {
            event.notDue(today, by, transaction.date, dueDay)
        } else {
            0L
        }
    }.total()
    // A card paid ahead does not add money, or pay for another card.
    return maxOf(0L, owed - notDue)
}

/** What is due on a card, split into normal [purchases] and installment [shares]. */
internal data class CardDebt(val purchases: Long, val shares: Long)

/**
 * [dueOnCard] in its two parts, which always add up to it. A payment is not marked for one or the other,
 * so it counts for the oldest debt first and what is still due is the newest.
 */
internal fun debtOnCard(
    soFar: List<Transaction>,
    card: Account,
    dueDay: Int,
    today: LocalDate,
    by: LocalDate,
): CardDebt {
    val (installments, others) = soFar.partition { (it.event as? Event.Installment)?.card == card }
    val shares = installments.flatMap { transaction ->
        val event = transaction.event as Event.Installment
        val ended = event.endedOn?.takeIf { event.hasEnded(today) }
        event.shareDates(transaction.date, dueDay)
            .map { (date, share) -> Debt(if (ended != null) minOf(date, ended) else date, share, isShare = true) }
    }.filter { it.date <= by }
    val purchases = others.flatMap { transaction ->
        transaction.postings.filter { it.account == card && it.amount < 0 }
            .map { Debt(transaction.date, -it.amount, isShare = false) }
    }

    var left = dueOnCard(soFar, card, dueDay, today, by)
    var unpaidShares = 0L
    var unpaidPurchases = 0L
    for (debt in (shares + purchases).sortedByDescending { it.date }) {
        val unpaid = minOf(left, debt.amount)
        if (debt.isShare) unpaidShares += unpaid else unpaidPurchases += unpaid
        left -= unpaid
    }
    return CardDebt(unpaidPurchases + left, unpaidShares)
}

private data class Debt(val date: LocalDate, val amount: Long, val isShare: Boolean)

/**
 * Spending in [category] from [from] to [to], both included. Refunds lower it. An installment counts the
 * shares due in those days, by the due day of its card in [dueDays]. A card not listed is due on the 1st.
 */
fun Ledger.spendingBetween(from: LocalDate, to: LocalDate, category: Account, dueDays: Map<Account, Int>): Long =
    transactions.map { transaction ->
        val event = transaction.event
        if (event is Event.Installment) {
            if (event.category != category) return@map 0L
            event.shareDates(transaction.date, dueDays[event.card] ?: 1)
                // Paid off early, the shares that were left all count on that day.
                .map { (date, share) -> (event.endedOn?.let { minOf(date, it) } ?: date) to share }
                .filter { (date, _) -> date in from..to }
                .map { (_, share) -> share }.total()
        } else if (transaction.date in from..to) {
            transaction.postings.filter { it.account == category }.map { it.amount }.total()
        } else {
            0L
        }
    }.total()

/** The shares of an installment whose due date has not passed. */
data class SharesLeft(val months: Int, val amount: Long)

/** [recorded] is the date of the transaction. None are left once it has ended. */
fun Event.Installment.sharesLeft(recorded: LocalDate, dueDay: Int?, today: LocalDate): SharesLeft {
    val left = sharesToCome(recorded, dueDay, today)
    return SharesLeft(left.size, left.map { (_, share) -> share }.total())
}

/** The next of the shares that [sharesLeft] counts, with the day it is due. Null when none is left. */
fun Event.Installment.nextShare(recorded: LocalDate, dueDay: Int?, today: LocalDate): Pair<LocalDate, Long>? =
    sharesToCome(recorded, dueDay, today).firstOrNull()

/** The shares that [sharesLeft] counts, each with the day it is due. */
fun Event.Installment.sharesToCome(recorded: LocalDate, dueDay: Int?, today: LocalDate): List<Pair<LocalDate, Long>> {
    if (hasEnded(today)) return emptyList()
    val day = dueDay ?: 1
    // Until a due date has come round since it was recorded, none of it has been asked for.
    val from = if (today <= nextDueDate(day, recorded)) LocalDate.MIN else today
    return shareDates(recorded, day).filter { (date, _) -> date >= from }
}

private fun Event.Installment.hasEnded(today: LocalDate): Boolean = endedOn?.let { it <= today } == true

// The part of an installment due after [by]. Nothing is, from the day it ended.
private fun Event.Installment.notDue(today: LocalDate, by: LocalDate, recorded: LocalDate, dueDay: Int): Long {
    if (hasEnded(today)) return 0
    return shareDates(recorded, dueDay).filter { (date, _) -> date > by }.map { (_, share) -> share }.total()
}

// Each share with the day it is due. An end date that has not come yet changes nothing.
private fun Event.Installment.shareDates(recorded: LocalDate, dueDay: Int): List<Pair<LocalDate, Long>> {
    val first = firstShareMonth(recorded)
    // A share cannot be due before the purchase. Then every share is due a month later. A running
    // installment was bought before its transaction date, so a share due before that is overdue.
    val wait = if (this is Event.InstallmentPurchase && first.dayOrLast(dueDay) < recorded) 1L else 0L
    return (0 until months).map {
        val month = first.plusMonths(it.toLong())
        month.plusMonths(wait).dayOrLast(dueDay) to scheduledShare(month, recorded)
    }
}
