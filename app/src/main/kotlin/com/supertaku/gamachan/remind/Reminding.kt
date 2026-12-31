package com.supertaku.gamachan.remind

import com.supertaku.gamachan.R
import com.supertaku.gamachan.cards.cardReminders
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.goals.goalDues
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.isReceived
import com.supertaku.gamachan.plan.openDues
import com.supertaku.gamachan.plan.paydays
import java.time.LocalDate

// Plain rules for what to remind of and when. Nothing here touches the phone.

/**
 * Something to be reminded of: a planned item's due date, or with [pay] a payday. The name of a payday is the goals it
 * sets something aside for, if any.
 */
data class Reminding(val name: String, val due: LocalDate, val pay: Boolean = false) {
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
    val bills = openDues(to)
        .filter { it.date >= from }
        .map { Reminding(it.item.name, it.date) } +
        cardReminders(today).map { Reminding(it.name, it.date) }

    // Paydays from before the records started are in the opening balances.
    val since = settings.paydaysSince ?: return bills
    val paydays = paydays()
    val goals = goalDues(today, to)
    val pay = paydays.between(from, to)
        .filter { it.date > since && !isReceived(paydays, it.scheduled, today) }
        .map { payday ->
            val names = goals.filter { it.date == payday.date }.map { it.goal.goal.name }.distinct()
            Reminding(listed(names), payday.date, pay = true)
        }
    return bills + pay
}

/** "Laptop", "Laptop and Trip", "Laptop, Trip and Car". */
private fun listed(names: List<String>): String =
    if (names.size < 2) names.joinToString() else names.dropLast(1).joinToString() + " and " + names.last()
