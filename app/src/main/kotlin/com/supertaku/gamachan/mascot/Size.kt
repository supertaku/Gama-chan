package com.supertaku.gamachan.mascot

import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.engine.safeToSpendParts
import com.supertaku.gamachan.engine.usualDailySpending
import com.supertaku.gamachan.home.learning
import com.supertaku.gamachan.plan.budget
import com.supertaku.gamachan.plan.paydays
import java.time.LocalDate

// Plain rules for his size and for quiet mode, SPEC.md section 4: nothing here saves anything.

/** His three shapes, the slimmest first. The names are stored: do not rename one without a migration. */
enum class MascotSize {
    SLIM,
    NORMAL,
    ROUND,
    ;

    /** The part of a file name that says which size it shows. */
    val file: String get() = name.lowercase()

    /** One step nearer to [wanted], or the same when he is there. */
    fun towards(wanted: MascotSize): MascotSize = entries[ordinal + wanted.compareTo(this).coerceIn(-1, 1)]
}

/** What has to be kept from one day to the next. */
data class MascotMemory(
    val size: MascotSize = MascotSize.NORMAL,
    /** The day he last changed size. */
    val sizedOn: LocalDate? = null,
    /** The day safe to spend was first seen below zero. Null while it is not. */
    val shortSince: LocalDate? = null,
)

/** The money that his size goes by, which a tap explains. */
sealed interface Reach {
    /** Too few days are recorded to know the usual spending. [day] is from 1 to 14. */
    data class Learning(val day: Int) : Reach

    /** No payday is ahead to count up to, so there is nothing to compare. */
    data object NoPayday : Reach

    data class Short(val payday: LocalDate) : Reach

    /** Safe to spend is [percent] of what the usual spending comes to until [payday], rounded down. */
    data class Share(val percent: Long, val payday: LocalDate) : Reach
}

// Bills typed in before any money is no reason for him to worry.
private fun Book.hasNoMoneyYet(today: LocalDate) = ledger.safeToSpendParts(budget(today), today)?.noMoneyYet == true

fun Book.reach(today: LocalDate): Reach {
    learning(settings.recordsSince, today)?.let { return Reach.Learning(it.day) }
    val budget = budget(today)
    if (hasNoMoneyYet(today)) return Reach.NoPayday
    return when (val safe = ledger.safeToSpend(budget, today)) {
        SafeToSpend.NoPayday -> Reach.NoPayday
        is SafeToSpend.Short -> Reach.Short(safe.payday)
        is SafeToSpend.Enough -> {
            val needed = Math.multiplyExact(ledger.usualDailySpending(budget, today) ?: 0L, safe.days)
            val percent = when {
                needed > 0 -> Math.multiplyExact(safe.amount, 100L) / needed
                // With no usual spending, anything at all lasts.
                else -> if (safe.amount > 0) 100L else 0L
            }
            Reach.Share(percent, safe.payday)
        }
    }
}

/** The size this much money calls for. Null leaves him as he is. */
val Reach.size: MascotSize?
    get() = when (this) {
        is Reach.Learning -> MascotSize.NORMAL
        Reach.NoPayday -> null
        is Reach.Short -> MascotSize.SLIM
        is Reach.Share -> when {
            percent >= 100 -> MascotSize.ROUND
            percent >= 50 -> MascotSize.NORMAL
            else -> MascotSize.SLIM
        }
    }

/** One step nearer to [wanted], unless he already changed today. */
fun MascotMemory.stepped(wanted: MascotSize?, today: LocalDate): MascotMemory =
    if (wanted == null || wanted == size || sizedOn == today) {
        this
    } else {
        copy(size = size.towards(wanted), sizedOn = today)
    }

/** What to keep after looking at the book [today]. The same as before when nothing changed. */
fun Book.remembered(today: LocalDate): MascotMemory {
    val old = settings.mascot
    if (hasNoMoneyYet(today)) return old.copy(shortSince = null)
    val shortSince = when (ledger.safeToSpend(budget(today), today)) {
        // A day still to come was saved while the phone's clock was wrong.
        is SafeToSpend.Short -> old.shortSince?.takeIf { it <= today } ?: today
        is SafeToSpend.Enough -> null
        SafeToSpend.NoPayday -> old.shortSince
    }
    return old.copy(shortSince = shortSince).stepped(reach(today).size, today)
}

/** How many paydays have to pass with safe to spend below zero. */
private const val QUIET_PAYDAYS = 2

/**
 * True once safe to spend has been below zero through two paydays, whether or not their money came. He then
 * makes no jokes, and Home lists what to pay for first.
 */
fun Book.isQuiet(today: LocalDate): Boolean {
    val since = settings.mascot.shortSince ?: return false
    if (ledger.safeToSpend(budget(today), today) !is SafeToSpend.Short || hasNoMoneyYet(today)) return false
    return paydays().between(since.plusDays(1), today).size >= QUIET_PAYDAYS
}

/** Whether he may joke now. Without jokes he still says the useful part. */
fun Book.mayJoke(today: LocalDate): Boolean = !settings.jokesMuted && !isQuiet(today)
