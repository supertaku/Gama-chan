package com.supertaku.gamachan.count

import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.Undoable
import com.supertaku.gamachan.data.count
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.plan.latePaydays
import com.supertaku.gamachan.plan.openDues
import com.supertaku.gamachan.setup.parseCentavos
import java.io.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// Counting cash once a week, and typing balances again after days away.

/** The days between one offer to count cash and the next. */
private const val COUNT_EVERY = 7L

/** This many days after the last entry counts as having been away. */
private const val AWAY_DAYS = 4L

/** What was typed for one account. An empty box leaves it as it is, and "0" says it is empty. */
data class CashCount(val accountId: Long, val typed: String = "") : Serializable

data class CountDraft(
    val counts: List<CashCount>,
    /** True when balances are typed again after days away. */
    val afterGap: Boolean = false,
) : Serializable

private fun Book.cashAccounts() = accounts.filter { it.kind == AccountKind.CASH && !it.hidden }

/** An empty box for each cash account. */
fun Book.cashCount(): CountDraft = CountDraft(cashAccounts().map { CashCount(it.id) })

/**
 * Whether Home offers to count cash: a week after the last count or "Not now", and at first a week after
 * records started.
 */
fun Book.coinCountOffered(today: LocalDate): Boolean {
    if (cashAccounts().isEmpty()) return false
    val last = settings.coinsAskedOn ?: settings.recordsSince ?: return false
    return ChronoUnit.DAYS.between(last, today) >= COUNT_EVERY
}

/** A box for each account of money and each card. */
fun Book.balanceRetype(): CountDraft = CountDraft(
    accounts.filter { (it.kind.isMoney || it.kind.isCard) && !it.hidden }.map { CashCount(it.id) },
    afterGap = true,
)

/**
 * Whether the owner is back after days without an entry and has not yet answered that. It is asked once: not
 * again until there is an entry from the day of the answer or later, and days have passed since.
 */
fun Book.backAfterGap(today: LocalDate): Boolean {
    val days = entries.map { it.transaction.date } + listOfNotNull(settings.recordsSince)
    val last = days.filter { it < today }.maxOrNull() ?: return false
    val answered = settings.gapAnsweredOn
    return ChronoUnit.DAYS.between(last, today) >= AWAY_DAYS && (answered == null || last >= answered)
}

/** Whether pay or a planned payment is waiting to be confirmed, which typing balances would count twice. */
fun Book.somethingUnconfirmed(today: LocalDate): Boolean =
    latePaydays(today).isNotEmpty() || openDues(today.minusDays(1)).isNotEmpty()

/**
 * Saves a correction for each box that differs, all or none. Throws [IllegalArgumentException] with a
 * message if a box is not an amount or all are empty.
 */
fun CountDraft.save(store: Store, today: LocalDate = LocalDate.now()): List<Undoable> {
    val real = counts.filter { it.typed.isNotBlank() }.associate {
        it.accountId to requireNotNull(parseCentavos(it.typed)) { "\"${it.typed.trim()}\" is not an amount." }
    }
    require(real.isNotEmpty()) { "Type at least one amount." }
    return store.count(real, today, afterGap)
}
