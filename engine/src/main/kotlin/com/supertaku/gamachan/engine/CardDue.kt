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

/** The shares of an installment whose due date has not passed. */
data class SharesLeft(val months: Int, val amount: Long)

/** [recorded] is the date of the transaction. None are left once it has ended. */
fun Event.Installment.sharesLeft(recorded: LocalDate, dueDay: Int?, today: LocalDate): SharesLeft {
    if (hasEnded(today)) return SharesLeft(0, 0)
    val day = dueDay ?: 1
    // Until a due date has come round since it was recorded, none of it has been asked for.
    val from = if (today <= nextDueDate(day, recorded)) LocalDate.MIN else today
    val left = shareDates(recorded, day).filter { (date, _) -> date >= from }
    return SharesLeft(left.size, left.map { (_, share) -> share }.total())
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
