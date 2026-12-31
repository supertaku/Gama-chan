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
import com.supertaku.gamachan.plan.isReceived
import com.supertaku.gamachan.plan.listed
import com.supertaku.gamachan.plan.openDues
import com.supertaku.gamachan.plan.paydays
import com.supertaku.gamachan.plan.placesOf
import com.supertaku.gamachan.plan.takesMoney
import java.time.LocalDate

// Plain rules for what to remind of and when. Nothing here touches the phone.

/** Whether the money of a bill is set aside. */
enum class Kept {
    /** It cannot be, as for a card. */
    NOT_ASKED,
    NONE,
    SOME,
    ALL,
}

/**
 * Something to be reminded of: a planned item's due date, or with [pay] a payday. The name of a payday is the goals and
 * bills it sets something aside for, if any.
 */
data class Reminding(
    val name: String,
    val due: LocalDate,
    val pay: Boolean = false,
    val kept: Kept = Kept.NOT_ASKED,
    /** The accounts with the money of a bill in them. Never how much it is, as a notification is seen by others. */
    val places: String = "",
) {
    /** A bill: the day before, the day and the day after. Pay: the day and the day after. */
    fun days(): List<LocalDate> =
        if (pay) listOf(due, due.plusDays(1)) else listOf(due.minusDays(1), due, due.plusDays(1))

    /** What to say on [day], one of [days], with [name] to fill in. */
    fun message(day: LocalDate): Int = when {
        pay -> when {
            day != due -> R.string.reminder_pay_late
            name.isEmpty() -> R.string.reminder_pay_today
            else -> R.string.reminder_pay_goals
        }
        day < due -> R.string.reminder_tomorrow
        day == due -> R.string.reminder_today
        else -> R.string.reminder_overdue
    }

    /** Where the money for it is on [day], with [places] to fill in. Null when there is nothing to say. */
    fun whereabouts(day: LocalDate): Int? = when (kept) {
        Kept.NOT_ASKED -> null
        // Once it is late there is nothing to set aside for any more.
        Kept.NONE -> R.string.reminder_not_kept.takeIf { day <= due }
        Kept.SOME -> R.string.reminder_partly_kept
        Kept.ALL -> R.string.reminder_kept
    }

    /** What Gama-chan adds to it when it is the only one. */
    fun said(day: LocalDate): Int = when {
        pay -> if (day == due) R.string.gama_remind_pay_today else R.string.gama_remind_pay_late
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
            val aside = money[due.bill].orEmpty().aside(due.item.amount)
            val kept = when {
                aside.full -> Kept.ALL
                aside.amount > 0 -> Kept.SOME
                takesMoney(due.item) -> Kept.NONE
                else -> Kept.NOT_ASKED
            }
            Reminding(due.item.name, due.date, kept = kept, places = placesOf(aside))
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
