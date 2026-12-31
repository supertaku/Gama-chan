package com.supertaku.gamachan.home

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.supertaku.gamachan.R
import com.supertaku.gamachan.budgets.Slices
import com.supertaku.gamachan.budgets.budgets
import com.supertaku.gamachan.budgets.slice
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.SafeToSpendParts
import com.supertaku.gamachan.engine.lastsUntil
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.engine.safeToSpendParts
import com.supertaku.gamachan.history.DayMoney
import com.supertaku.gamachan.history.dayMoney
import com.supertaku.gamachan.plan.Coming
import com.supertaku.gamachan.plan.budget
import com.supertaku.gamachan.plan.coming
import com.supertaku.gamachan.plan.upcoming
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// Plain rules for Home: nothing here saves anything.

/** The days of records it takes before "lasts until" is shown. The engine has the same rule. */
internal const val LEARNING_DAYS = 14

private const val DUES = 3

/** What can be said about how fast the owner usually spends. */
sealed interface Pace {
    /** Too few days are recorded to say. [day] is from 1 to [LEARNING_DAYS]. */
    data class Learning(val day: Int) : Pace

    /** At the usual pace, safe to spend runs out on [until]. */
    data class Lasts(val until: LocalDate) : Pace
}

/** Everything Home shows. */
data class Home(
    val safe: SafeToSpend,
    /** How [safe] was worked out. Null when no payday is ahead. */
    val parts: SafeToSpendParts?,
    /** Null when there is nothing to say: short, no payday ahead, or no usual spending. */
    val pace: Pace?,
    /** The next few things to pay, overdue ones first. Goals are not listed: they get their share when the pay is split. */
    val dues: List<Coming>,
    /** What was recorded today, the newest first. */
    val entries: List<Entry>,
    /** What those come to, or null when money only moved. */
    val total: DayMoney?,
    /** How safe to spend is divided over the budgets. Null when there are none or there is nothing to divide. */
    val slices: Slices? = null,
)

fun Book.home(today: LocalDate): Home {
    val budget = budget(today)
    val safe = ledger.safeToSpend(budget, today)
    val upcoming = upcoming(today)
    val entries = done.filter { it.transaction.date == today }.sortedByDescending { it.transaction.id }
    return Home(
        safe = safe,
        parts = ledger.safeToSpendParts(budget, today),
        pace = if (safe is SafeToSpend.Enough) {
            learning(settings.recordsSince, today) ?: ledger.lastsUntil(budget, today)?.let { Pace.Lasts(it) }
        } else {
            null
        },
        dues = coming(upcoming.before + upcoming.after + upcoming.later).take(DUES),
        entries = entries,
        total = dayMoney(entries),
        slices = (safe as? SafeToSpend.Enough)?.let { budgets(today).slice(it.amount) },
    )
}

/** The first day of records is day 1. Null once there are enough. */
internal fun learning(since: LocalDate?, today: LocalDate): Pace.Learning? {
    val days = ChronoUnit.DAYS.between(since ?: return null, today)
    return if (days < LEARNING_DAYS) Pace.Learning(days.toInt() + 1) else null
}

/** An amount taken off to get to safe to spend. The colours are for the dark green card. */
enum class SumPart(@StringRes val label: Int, val color: Color, val amount: (SafeToSpendParts) -> Long) {
    BILLS(R.string.sum_bills, Color(0xFFB9A6F2), { it.bills }),
    FAMILY(R.string.sum_family, Color(0xFFF4A3B8), { it.family }),
    LOANS(R.string.sum_loans, Color(0xFFF2B48A), { it.loans }),
    CARDS(R.string.sum_cards, Color(0xFF8FC1EE), { it.cardDebt }),
    INSTALLMENTS(R.string.sum_installments, Color(0xFF86D3DB), { it.installments }),
    GOALS(R.string.sum_goals, Color(0xFFF0CF7A), { it.goals }),
    LATER_BILLS(R.string.sum_later_bills, Color(0xFFD9C2A6), { it.laterBills }),
    CUSHION(R.string.sum_cushion, Color(0xFFC9D3D0), { it.cushionKept }),
    ;

    /** Whether its label names the payday it is counted up to. */
    val dated: Boolean get() = this == BILLS || this == FAMILY || this == LOANS || this == INSTALLMENTS
}

/**
 * The amounts taken off, in order. One that is zero is left out. The money less these is what is safe to spend, or
 * what is still to get ready.
 */
fun SafeToSpendParts.lines(): List<Pair<SumPart, Long>> =
    SumPart.entries.map { it to it.amount(this) }.filter { it.second != 0L }
