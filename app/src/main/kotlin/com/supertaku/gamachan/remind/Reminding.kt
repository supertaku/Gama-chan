package com.supertaku.gamachan.remind

import com.supertaku.gamachan.R
import com.supertaku.gamachan.cards.cardReminders
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.goals.goalDues
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.MOVED_DAYS
import com.supertaku.gamachan.plan.aside
import com.supertaku.gamachan.plan.bill
import com.supertaku.gamachan.plan.billMoney
import com.supertaku.gamachan.plan.billShares
import com.supertaku.gamachan.plan.freeIn
import com.supertaku.gamachan.plan.isReceived
import com.supertaku.gamachan.plan.lacksKept
import com.supertaku.gamachan.plan.listed
import com.supertaku.gamachan.plan.openDues
import com.supertaku.gamachan.plan.paydays
import com.supertaku.gamachan.plan.placesOf
import com.supertaku.gamachan.plan.takesMoney
import java.time.LocalDate

// Plain rules for what to remind of and when. Nothing here touches the phone.

/** How the money of a payment stands. */
enum class Kept {
    /** It is not the owner's to make ready, as for a card. */
    NOT_ASKED,

    /** The account does not have enough for it. */
    SHORT,

    /** There is enough, but the owner has not said that it is for this. */
    NOT_READY,
    READY,
}

/** A payment that is not ready is told of this many days before, while there is time to move money. */
private const val EARLY_DAYS = 3L

/**
 * Something to be reminded of: a planned item's due date, or with [pay] a payday. The name of a payday is the goals and
 * bills it sets something aside for, if any.
 */
data class Reminding(
    val name: String,
    val due: LocalDate,
    val pay: Boolean = false,
    val kept: Kept = Kept.NOT_ASKED,
    /** Where the money of a payment is, or should be. Never how much it is, as a notification is seen by others. */
    val places: String = "",
) {
    /** A bill: the day before, the day and the day after, and earlier when it is not ready. Pay: the day and the day after. */
    fun days(): List<LocalDate> {
        if (pay) return listOf(due, due.plusDays(1))
        val early = due.minusDays(EARLY_DAYS).takeIf { kept == Kept.SHORT || kept == Kept.NOT_READY }
        return listOfNotNull(early, due.minusDays(1), due, due.plusDays(1))
    }

    /** What to say on [day], one of [days], with [name] to fill in. */
    fun message(day: LocalDate): Int = when {
        pay -> when {
            day != due -> R.string.reminder_pay_late
            name.isEmpty() -> R.string.reminder_pay_today
            else -> R.string.reminder_pay_goals
        }
        day < due.minusDays(1) -> R.string.reminder_early
        day < due -> R.string.reminder_tomorrow
        day == due -> R.string.reminder_today
        else -> R.string.reminder_overdue
    }

    /** How the money for it stands on [day], with [places] to fill in. Null when there is nothing to say. */
    fun whereabouts(day: LocalDate): Int? = when (kept) {
        Kept.NOT_ASKED -> null
        Kept.SHORT -> R.string.reminder_short
        // Once it is late it is time to pay it, not to get it ready.
        Kept.NOT_READY -> R.string.reminder_not_ready.takeIf { day <= due }
        Kept.READY -> R.string.reminder_ready
    }

    /** What Gama-chan adds to it when it is the only one. */
    fun said(day: LocalDate): Int = when {
        pay -> if (day == due) R.string.gama_remind_pay_today else R.string.gama_remind_pay_late
        day < due.minusDays(1) -> R.string.gama_remind_early
        day < due -> R.string.gama_remind_tomorrow
        day == due -> R.string.gama_remind_today
        else -> R.string.gama_remind_late
    }
}

fun remindersOn(items: List<Reminding>, day: LocalDate): List<Reminding> = items.filter { day in it.days() }

/** The first day from [today] on with something to say, leaving out [shown], which has had its turn. */
fun nextReminderDay(items: List<Reminding>, today: LocalDate, shown: LocalDate?): LocalDate? = items
    .flatMap { it.days() }
    .filter { it >= today && it != shown }
    .minByOrNull { it.toEpochDay() }

/**
 * Bills not yet paid or skipped, cards with something due, and paydays not yet confirmed, that still have a
 * reminder from [today].
 */
fun Book.reminding(today: LocalDate): List<Reminding> {
    val from = today.minusDays(1)
    val to = today.plusDays(FAR_DAYS)
    val money = billMoney()
    val bills = openDues(to)
        .filter { it.date >= from }
        .map { due ->
            if (!takesMoney(due.item)) return@map Reminding(due.item.name, due.date)
            val aside = money[due.bill].orEmpty().aside(due.item.amount)
            val spent = aside.places.keys.find(::lacksKept)
            val from = spent ?: due.item.accountId
            val kept = when {
                spent != null -> Kept.SHORT
                aside.full -> Kept.READY
                freeIn(from) < aside.missing -> Kept.SHORT
                else -> Kept.NOT_READY
            }
            val places = if (kept == Kept.READY) placesOf(aside) else accounts.first { it.id == from }.name
            Reminding(due.item.name, due.date, kept = kept, places = places)
        } +
        cardReminders(today).map { Reminding(it.name, it.date) }

    // Paydays from before the records started are in the opening balances.
    val since = settings.paydaysSince ?: return bills
    val paydays = paydays()
    val goals = goalDues(today, to)
    val soon = today.plusDays(MOVED_DAYS)
    val pay = paydays.between(from, to)
        .filter { it.date > since && !isReceived(paydays, it.scheduled, today) }
        .map { payday ->
            val saved = goals.filter { it.date == payday.date }.map { it.goal.goal.name }
            // Only for the one that is close: what is still missing by a later one cannot be known yet.
            val owed = if (payday.date <= soon) billShares(payday.date, today).map { it.due.item.name } else emptyList()
            Reminding(listed((owed + saved).distinct()), payday.date, pay = true)
        }
    return bills + pay
}
