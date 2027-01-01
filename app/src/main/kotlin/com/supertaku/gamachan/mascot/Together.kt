package com.supertaku.gamachan.mascot

import com.supertaku.gamachan.cards.allInstallments
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.plan.paymentsMade
import com.supertaku.gamachan.statistics.income
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// Plain rules for the totals on his ID. Nothing here saves anything: all of it is counted from the records, so an
// entry that is undone or removed is not in it either.

/** What the owner and Gama-chan have done since the first day. */
data class Together(
    val since: LocalDate,
    /** The first day is day 1. */
    val days: Long,
    val billsPaid: Int,
    /** All money received, such as pay, in centavos. The same as the months in Statistics added up. */
    val moneyIn: Long,
    val entries: Int,
    val paydays: Int,
    /** Those with all they need, and those the owner finished. */
    val goals: Int,
    /** Loans the owner paid back in full, and installments with nothing left to pay. */
    val paidOff: Int,
)

fun Book.together(today: LocalDate): Together {
    val since = settings.recordsSince ?: done.minOfOrNull { it.transaction.date } ?: today
    val ids = entries.mapTo(HashSet()) { it.transaction.id }
    // A card's own bill is paid without being planned.
    val planned = plans.settled.filter { it.paidAmount != null || it.transactionId in ids }
    val byPlan = planned.mapNotNullTo(HashSet()) { it.transactionId }
    val cardPayments = entries.count { it.transaction.event is Event.CardPayment && it.transaction.id !in byPlan }
    return Together(
        since = since,
        days = maxOf(1, ChronoUnit.DAYS.between(since, today) + 1),
        billsPaid = planned.size + cardPayments,
        moneyIn = entries.income(),
        entries = done.size,
        paydays = plans.paydays.count { it.transactionId in ids },
        // Savings without an end are never reached.
        goals = goals().count { it.goal.target > 0 && (!it.open || it.toGo == 0L) },
        paidOff = loansPaidBack() + installmentsFinished(today),
    )
}

/** One person can be paid back in full more than once. */
private fun Book.loansPaidBack(): Int {
    val left = HashMap<Long, Long>()
    var times = 0
    for (entry in entries.sortedWith(compareBy({ it.transaction.date }, { it.transaction.id }))) {
        val changes = entry.transaction.postings.filter { it.account.kind == AccountKind.I_OWE }.groupBy { it.account.id }
        for ((person, postings) in changes) {
            val before = left[person] ?: 0L
            // What is owed is below zero in the records.
            val after = before - postings.sumOf { it.amount }
            if (before > 0 && after <= 0) times++
            left[person] = after
        }
    }
    return times
}

private fun Book.installmentsFinished(today: LocalDate): Int {
    val onCards = entries.count { it.transaction.event is Event.Installment } - allInstallments(today).size
    val direct = plans.planned.count { it.installment && it.payments != null && paymentsMade(it) >= it.payments }
    return maxOf(0, onCards) + direct
}
