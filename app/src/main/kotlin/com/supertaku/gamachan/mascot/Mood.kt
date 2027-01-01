package com.supertaku.gamachan.mascot

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.usualDailySpending
import com.supertaku.gamachan.history.category
import com.supertaku.gamachan.home.Home
import com.supertaku.gamachan.plan.Due
import com.supertaku.gamachan.plan.budget
import com.supertaku.gamachan.plan.latePaydays
import com.supertaku.gamachan.plan.upcoming
import java.time.LocalDate

// Plain rules for what he says about the day, SPEC.md section 4. The words are in Lines.kt.

/** How the day's line begins. It goes by the money left until payday, as his size does. */
enum class Feel {
    /** Enough for the usual spending, or more. */
    COMFORTABLE,

    /** At least half of it. */
    FAIR,

    /** Less than half. */
    TIGHT,

    /** Not known yet: he is still learning, or no payday is ahead. */
    UNKNOWN,
}

/** The next payment, if it is close. [days] is 0 for today. */
data class NextDue(val name: String, val days: Int, val date: LocalDate)

/** What he has to say about the day on Home. Nothing here holds what is left per day: the card under it does. */
sealed interface Mood {
    /** A payday has come and its money is not confirmed. [today] is false when it is late. */
    data class PayExpected(val today: Boolean) : Mood

    /** Quiet mode. What to pay for first is listed beside it. */
    data object Quiet : Mood

    /** The money does not cover what is due before [payday]. */
    data class GetReady(val payday: LocalDate) : Mood

    /** Payments past their date. [name] is there when it is only one. */
    data class Overdue(val count: Int, val name: String?) : Mood

    /** Several payments within a few days, the last of them on [until]. */
    data class BillsSoon(val count: Int, val until: LocalDate) : Mood

    data class Day(
        val feel: Feel,
        /** Everything spent today, as the list of today adds up. */
        val spent: Long,
        /** Whether [spent] is still no more than on a usual day. */
        val little: Boolean,
        val next: NextDue?,
        /** Family, health or debt is part of the day, so he does not joke about it. */
        val serious: Boolean,
    ) : Mood
}

/** How long after a payday its money is still asked about. */
private const val PAY_DAYS = 3L

/** "Soon" is up to this many days from today. */
private const val SOON_DAYS = 3L

/** A payment further off than this is not named. Up to here its weekday says which day is meant. */
private const val NAMED_DAYS = 6L

/** What he says on Home [today]. The first of these that is true: pay, quiet, money to get ready, bills, the day. */
fun Book.mood(home: Home, today: LocalDate): Mood {
    val expected = latePaydays(today).filter { it.date >= today.minusDays(PAY_DAYS) }
    if (expected.isNotEmpty()) return Mood.PayExpected(expected.any { it.date == today })
    if (isQuiet(today)) return Mood.Quiet
    home.parts?.takeIf { it.toReady > 0 }?.let { return Mood.GetReady(it.payday) }

    val dues = upcoming(today).let { it.before + it.after + it.later }
        .filter { it.date <= today.plusDays(NAMED_DAYS) }
        .sortedBy { it.date.toEpochDay() }
    val overdue = dues.filter { it.date < today }
    if (overdue.isNotEmpty()) return Mood.Overdue(overdue.size, overdue.singleOrNull()?.item?.name)
    val soon = dues.filter { it.date <= today.plusDays(SOON_DAYS) }
    if (soon.size > 1) return Mood.BillsSoon(soon.size, soon.last().date)

    val spent = spentOn(home)
    val next = dues.firstOrNull()
    val feel = when (val reach = reach(today)) {
        is Reach.Learning, Reach.NoPayday -> Feel.UNKNOWN
        is Reach.Short -> Feel.TIGHT
        is Reach.Share -> when (reach.size) {
            MascotSize.ROUND -> Feel.COMFORTABLE
            MascotSize.SLIM -> Feel.TIGHT
            else -> Feel.FAIR
        }
    }
    // While his usual spending is not known, what is left for each day is the measure.
    val measure = if (feel == Feel.UNKNOWN) {
        (home.safe as? SafeToSpend.Enough)?.perDay
    } else {
        ledger.usualDailySpending(budget(today), today)
    }
    return Mood.Day(
        feel = feel,
        spent = spent,
        little = spent <= (measure ?: 0L),
        next = next?.let { NextDue(it.item.name, (it.date.toEpochDay() - today.toEpochDay()).toInt(), it.date) },
        serious = next != null && isSerious(next) || home.entries.any { isSerious(it.transaction.event) },
    )
}

// Everything that counts as spending today, a refund taken off.
private fun spentOn(home: Home): Long = home.entries
    .flatMap { it.transaction.postings }
    .filter { it.account.kind == AccountKind.EXPENSE }
    .sumOf { it.amount }
    .coerceAtLeast(0)

internal fun AccountRow.isSerious(): Boolean = isStarter("Family") || isStarter("Health")

private fun Book.isSerious(category: Account?): Boolean =
    category != null && accounts.any { it.id == category.id && it.isSerious() }

private fun Book.isSerious(due: Due): Boolean = due.item.cardId != null || due.item.lenderId != null ||
    accounts.any { it.id == due.item.categoryId && it.isSerious() }

/** Family support, medical costs and debt: never joked about. Money lent and got back is told apart elsewhere. */
internal fun Book.isSerious(event: Event): Boolean = when (event) {
    is Event.CardPayment,
    is Event.CardCharge,
    is Event.Installment,
    is Event.Borrow,
    is Event.Repay,
    is Event.Lend,
    is Event.GiveUpLoan,
    is Event.CardPurchaseForSomeone,
    -> true
    is Event.OpeningBalance -> event.account.kind.isDebt || event.account.kind.isLoan
    else -> isSerious(event.category())
}

/** The clip for this mood, played once as Home is opened. Null leaves him at rest. */
fun Mood.clip(jokes: Boolean): Clip? = when (this) {
    is Mood.PayExpected -> Clip.LOOK_AROUND
    Mood.Quiet -> null
    is Mood.GetReady -> Clip.CAREFUL
    is Mood.Overdue, is Mood.BillsSoon -> Clip.BILL_DUE
    is Mood.Day -> when (feel) {
        Feel.COMFORTABLE -> if (jokes && !serious) Clip.COMFORTABLE else Clip.LOOK_AROUND
        Feel.TIGHT -> Clip.CAREFUL
        Feel.FAIR, Feel.UNKNOWN -> Clip.LOOK_AROUND
    }
}

/** [clip] on opening the app at this [hour]. On a calm day he has just woken up, or can hardly keep his eyes open. */
fun greeting(clip: Clip?, hour: Int): Clip? = when {
    clip != Clip.LOOK_AROUND && clip != Clip.COMFORTABLE -> clip
    hour in 5..8 -> Clip.MORNING
    hour >= 22 || hour < 4 -> Clip.DROWSY
    else -> clip
}

/** What the clip goes by. When the mood changes but not its kind, no clip is played again. */
val Mood.kind: Any get() = if (this is Mood.Day) feel else javaClass
