package com.supertaku.gamachan.plan

import androidx.annotation.StringRes
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.PlannedRow
import java.time.LocalDate

// Plain rules: nothing here saves anything, and nothing here knows about screens.

/** How often a planned item comes round. [code] is what is stored. */
enum class Repeat(val code: String, @StringRes val label: Int) {
    ONCE("once", R.string.repeat_once),
    WEEKLY("weekly", R.string.repeat_weekly),
    MONTHLY("monthly", R.string.repeat_monthly),
    YEARLY("yearly", R.string.repeat_yearly),
    ;

    companion object {
        fun of(code: String): Repeat = entries.first { it.code == code }
    }
}

/** How far ahead to look for something that may be a year away. */
internal const val FAR_DAYS = 400L

/** Every due date of this item up to [last], earliest first. A month without the day means its last day. */
fun PlannedRow.dueDates(last: LocalDate): List<LocalDate> {
    val first = LocalDate.ofEpochDay(firstDue)
    // Each is counted from the first date, so a bill on the 31st goes back to the 31st after February.
    val dates = when (Repeat.of(repeats)) {
        Repeat.ONCE -> sequenceOf(first)
        Repeat.WEEKLY -> generateSequence(0L) { it + 1 }.map { first.plusWeeks(it) }
        Repeat.MONTHLY -> generateSequence(0L) { it + 1 }.map { first.plusMonths(it) }
        Repeat.YEARLY -> generateSequence(0L) { it + 1 }.map { first.plusYears(it) }
    }
    return dates.takeWhile { it <= last }.toList()
}

/**
 * One payment still to make. With [auto] it is a card's own, shown without the owner adding it: [item] is
 * then made up for the list and saved nowhere.
 */
data class Due(val item: PlannedRow, val date: LocalDate, val auto: Boolean = false)

/**
 * Every planned payment not yet made or skipped that is due up to [last], overdue ones included, earliest
 * first. One paid by an entry that has since been removed is open again.
 */
fun Book.openDues(last: LocalDate): List<Due> {
    val made = entries.map { it.transaction.id }.toSet()
    val settled = plans.settled
        .filter { it.transactionId == null || it.transactionId in made }
        .map { it.plannedId to it.due }
        .toSet()
    return plans.planned
        .flatMap { item -> item.dueDates(last).map { Due(item, it) } }
        .filter { (it.item.id to it.date.toEpochDay()) !in settled }
        .sortedWith(compareBy<Due> { it.date }.thenBy { it.item.id })
}
