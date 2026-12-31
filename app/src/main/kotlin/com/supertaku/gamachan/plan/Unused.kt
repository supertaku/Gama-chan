package com.supertaku.gamachan.plan

import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.safeToSpendParts
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.goals.savingsGoal
import com.supertaku.gamachan.ui.plainAmount
import java.time.LocalDate

// What is left of the last pay when the next one arrives. It goes to Savings.

/**
 * What was still safe to spend up to the payday on [scheduled], before its pay is in. Bills due after it are for the
 * new pay, so they take nothing off. Zero without savings for it to go to.
 */
fun Book.unusedBefore(scheduled: LocalDate, today: LocalDate): Long {
    if (savingsGoal() == null) return 0L
    val until = maxOf(paydays().dateOf(scheduled), today)
    return maxOf(0L, ledger.safeToSpendParts(budget(today, until), today, until)?.left ?: 0L)
}

/**
 * That amount as it is filled in with the pay in [draft]. Never so much that nothing would be safe to spend after it.
 * Null when nothing is unused, there are no savings, or the pay is for no payday.
 */
fun Book.unusedFor(
    draft: EntryDraft,
    scheduled: LocalDate?,
    goals: Map<Long, Long>,
    today: LocalDate,
    bills: Map<BillDue, Long> = emptyMap(),
): String? {
    if (scheduled == null || savingsGoal() == null) return null
    val unused = unusedBefore(scheduled, today)
    if (unused == 0L) return null
    val fits = when (val after = safeAfterPay(draft, scheduled, goals, today, bills = bills)) {
        is SafeToSpend.Enough -> minOf(unused, after.amount)
        is SafeToSpend.Short -> 0L
        // Not known yet, as the amount is still to be typed.
        SafeToSpend.NoPayday, null -> unused
    }
    return if (fits > 0) plainAmount(fits) else ""
}
