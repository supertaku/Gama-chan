package com.supertaku.gamachan.ahead

import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.BalanceAhead
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.balanceAhead
import com.supertaku.gamachan.home.LEARNING_DAYS
import com.supertaku.gamachan.home.learning
import com.supertaku.gamachan.plan.budget
import com.supertaku.gamachan.plan.latePaydays
import com.supertaku.gamachan.plan.openDues
import com.supertaku.gamachan.plan.paydays
import java.time.LocalDate

// Plain rules for Balance ahead: nothing here saves anything. The sums are the engine's.

/** What the guess takes the next pay to be. */
sealed interface PayGuess {
    /** The [usual] pay as the owner typed it, or else like the last one that was confirmed. */
    data class Counted(val amount: Long, val usual: Boolean = false) : PayGuess

    /** No pay has been confirmed yet. */
    data object NotKnown : PayGuess

    /** Irregular pay has no amount to expect. */
    data object Irregular : PayGuess

    /** The last one went into an account that is not for spending. */
    data object NotForSpending : PayGuess
}

sealed interface Ahead {
    /** Too few days are recorded to guess from. [day] is from 1 to [LEARNING_DAYS]. */
    data class Learning(val day: Int) : Ahead

    data object NoPayday : Ahead

    data class Guess(
        val ahead: BalanceAhead,
        val pay: PayGuess,
        /** No payday after the next one is known, so the guess stops before the next one. */
        val stopsEarly: Boolean,
        /** Some pay is due or late and not confirmed, and is not counted. */
        val latePay: Boolean,
        /** What is planned on each day, by name. */
        val planned: Map<LocalDate, List<String>>,
    ) : Ahead
}

// The last pay the current schedule brought in, and where it went.
private fun Book.lastPayEvent(): Event.Income? {
    val since = settings.scheduleSince?.toEpochDay() ?: Long.MIN_VALUE
    val made = entries.associate { it.transaction.id to it.transaction }
    return plans.paydays
        .filter { it.scheduled >= since }
        .mapNotNull { row -> row.transactionId?.let { made[it] } }
        .maxByOrNull { it.id }
        ?.event as? Event.Income
}

private fun Book.payGuess(spending: Set<Long>): PayGuess {
    val usual = settings.usualPay
    if (usual == null && settings.paySchedule is PaySchedule.Irregular) return PayGuess.Irregular
    val last = lastPayEvent()
    return when {
        last != null && last.to.id !in spending -> PayGuess.NotForSpending
        usual != null -> PayGuess.Counted(usual, usual = true)
        last == null -> PayGuess.NotKnown
        else -> PayGuess.Counted(last.amount)
    }
}

/**
 * The money for spending from [today] to the day before the payday after next. Hidden until there are 14 days
 * of records.
 */
fun Book.ahead(today: LocalDate): Ahead {
    val since = settings.recordsSince ?: return Ahead.Learning(1)
    learning(since, today)?.let { return Ahead.Learning(it.day) }
    val paydays = paydays()
    val payday = paydays.next(ledger, today)?.date ?: return Ahead.NoPayday
    val following = paydays.next(ledger, payday)?.date
    val end = (following ?: payday).minusDays(1)

    val budget = budget(today, until = end)
    val pay = payGuess(budget.spendingAccounts.map { it.id }.toSet())
    val amount = (pay as? PayGuess.Counted)?.amount ?: 0L
    val planned = openDues(end)
        // A card payment is left out: the card debt is held back already.
        .filter { it.item.cardId == null }
        .groupBy({ maxOf(it.date, today) }, { it.item.name })

    return Ahead.Guess(
        ahead = ledger.balanceAhead(budget, today, end, payday, amount),
        pay = pay,
        stopsEarly = following == null,
        latePay = latePaydays(today).isNotEmpty(),
        planned = planned,
    )
}

/** Whether the calendar offers to open it. */
fun Book.canLookAhead(today: LocalDate): Boolean =
    learning(settings.recordsSince, today) == null && settings.recordsSince != null &&
        paydays().next(ledger, today) != null
