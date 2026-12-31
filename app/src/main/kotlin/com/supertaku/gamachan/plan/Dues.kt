package com.supertaku.gamachan.plan

import androidx.annotation.StringRes
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.engine.Paydays
import java.time.LocalDate

// Plain rules: nothing here saves anything, and nothing here knows about screens.

/** How often a planned item comes round. [code] is what is stored. */
enum class Repeat(val code: String, @StringRes val label: Int) {
    ONCE("once", R.string.repeat_once),
    PAYDAY("payday", R.string.repeat_payday),

    /** No longer offered. One saved before goes on. */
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

/** A payday is not moved further than this from where the schedule puts it. */
internal const val MOVED_DAYS = 31L

/** A date something is due on, and the [key] it is settled by. They differ only for a payday that moved. */
private data class DueDate(val date: LocalDate, val key: LocalDate = date)

// Every due date of this item up to [last], earliest first. A month without the day means its last day.
private fun PlannedRow.dueDates(paydays: Paydays, scheduleSince: LocalDate?, last: LocalDate): List<DueDate> {
    val first = LocalDate.ofEpochDay(firstDue)
    if (Repeat.of(repeats) == Repeat.PAYDAY) {
        // Days the schedule of now had before it was chosen were never paydays.
        val start = scheduleSince?.plusDays(1)?.takeIf { it > first } ?: first
        // Looked for from earlier on, as a payday may have been moved.
        return paydays.between(first.minusDays(MOVED_DAYS), last)
            .filter { it.scheduled >= start }
            .map { DueDate(it.date, it.scheduled) }
    }
    // Each is counted from the first date, so a bill on the 31st goes back to the 31st after February.
    val dates = when (Repeat.of(repeats)) {
        Repeat.ONCE -> sequenceOf(first)
        Repeat.WEEKLY -> generateSequence(0L) { it + 1 }.map { first.plusWeeks(it) }
        Repeat.MONTHLY -> generateSequence(0L) { it + 1 }.map { first.plusMonths(it) }
        Repeat.YEARLY -> generateSequence(0L) { it + 1 }.map { first.plusYears(it) }
        Repeat.PAYDAY -> error("Handled above")
    }
    return dates.takeWhile { it <= last }.map { DueDate(it) }.toList()
}

/** How many payments of this item are made: "3" of "3 of 12 paid". One passed over is not among them. */
fun Book.paymentsMade(item: PlannedRow): Int =
    plans.settled.count { it.plannedId == item.id && (it.transactionId != null || it.paidAmount != null) }

/** The closest dates a new bill typed as [draft] is due on, two at most. None when no payday is known for it. */
fun Book.closestDates(draft: PlannedDraft): List<LocalDate> {
    val row = PlannedRow(name = "", amount = 0, firstDue = draft.due, repeats = draft.repeat.code, accountId = 0)
    val last = LocalDate.ofEpochDay(draft.due).plusDays(FAR_DAYS)
    return row.dueDates(paydays(), settings.scheduleSince, last).take(2).map { it.date }
}

/**
 * One payment still to make. With [auto] it is a card's own, shown without the owner adding it: [item] is
 * then made up for the list and saved nowhere.
 */
data class Due(
    val item: PlannedRow,
    val date: LocalDate,
    val auto: Boolean = false,
    /** What it is paid or skipped by. Not [date] for a payday that was moved. */
    val key: LocalDate = date,
)

/** The item as it is for the date settled by [due]: with what the bill says, once that is typed for an estimate. */
fun PlannedRow.on(due: Long): PlannedRow {
    val actual = actualAmount?.takeIf { estimated && actualDue == due } ?: return this
    return copy(amount = actual, estimated = false)
}

/**
 * Every planned payment still to make that is due up to [last], overdue ones included, earliest first. A
 * loan repayment is among them only while something is owed, and never for more than is left.
 */
fun Book.openDues(last: LocalDate): List<Due> = withinLoans(unsettledDues(last))

/**
 * Every planned date not yet paid or skipped up to [last], as planned. One paid by an entry that has since
 * been removed is open again.
 */
internal fun Book.unsettledDues(last: LocalDate): List<Due> {
    val made = entries.map { it.transaction.id }.toSet()
    val settled = plans.settled
        .filter { it.transactionId == null || it.transactionId in made }
        .map { it.plannedId to it.due }
        .toSet()
    val paydays = paydays()
    return plans.planned
        .flatMap { item ->
            val dates = item.dueDates(paydays, settings.scheduleSince, last)
            // One with a last payment stops after it. Those dealt with before its first date was changed count.
            val left = item.payments?.let { all ->
                val first = dates.firstOrNull()?.key?.toEpochDay() ?: return@flatMap emptyList()
                maxOf(0, all - settled.count { (id, due) -> id == item.id && due < first })
            }
            dates.take(left ?: Int.MAX_VALUE).map { Due(item.on(it.key.toEpochDay()), it.date, key = it.key) }
        }
        .filter { (it.item.id to it.key.toEpochDay()) !in settled }
        .sortedWith(compareBy<Due> { it.date }.thenBy { it.item.id })
}

// The earliest dates get what is left first. A date from before the loan running now, when an earlier one
// was paid off, belonged to that earlier one.
private fun Book.withinLoans(dues: List<Due>): List<Due> {
    val loans = HashMap<Long, Owing>()
    val left = HashMap<Long, Long>()
    return dues.mapNotNull { due ->
        val lender = due.item.lenderId ?: return@mapNotNull due
        val loan = loans.getOrPut(lender) { owing(lender) }
        val remaining = left[lender] ?: loan.left
        if (remaining <= 0 || loan.since != null && due.date < loan.since) return@mapNotNull null
        val interest = due.item.interest ?: 0
        val principal = minOf(due.item.amount - interest, remaining)
        left[lender] = remaining - principal
        due.copy(item = due.item.copy(amount = principal + interest))
    }
}

/** What is owed to a lender, and when the debt running now began, if an earlier one was paid off first. */
private data class Owing(val left: Long, val since: LocalDate?)

private fun Book.owing(lenderId: Long): Owing {
    val days = entries
        .flatMap { entry ->
            entry.transaction.postings
                .filter { it.account.id == lenderId }
                // Owed is below zero in a posting.
                .map { entry.transaction.date to -it.amount }
        }
        .groupBy({ it.first }, { it.second })
        .entries.sortedBy { it.key.toEpochDay() }

    var left = 0L
    var paidOff = false
    var since: LocalDate? = null
    for ((date, amounts) in days) {
        val before = left
        left += amounts.sum()
        if (paidOff && before <= 0 && left > 0) since = date
        if (before > 0 && left <= 0) paidOff = true
    }
    return Owing(left, since)
}
