package com.supertaku.gamachan.accounts

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.history.named
import java.time.LocalDate
import java.time.YearMonth

// Plain rules for the page of an account: nothing here saves anything.

/** What came in and went out of an account in a month, both zero or more. */
data class InAndOut(val cameIn: Long, val wentOut: Long)

/** What an entry changed in this account, below zero for what went out. */
fun Entry.changeIn(account: AccountRow): Long =
    transaction.postings.filter { it.account.id == account.id }.sumOf { it.amount }

/** Everything recorded with an account, the latest first, but for what it started with. */
fun Book.entriesOf(account: AccountRow): List<Entry> = entries
    .filter { entry ->
        entry.transaction.event !is Event.OpeningBalance && entry.transaction.event.named().any { it.id == account.id }
    }
    .sortedWith(compareByDescending<Entry> { it.transaction.date }.thenByDescending { it.transaction.id })

/** The month [today] is in. A corrected balance is not money that moved, and a running installment is old debt. */
fun Book.inAndOut(account: AccountRow, today: LocalDate): InAndOut {
    val month = YearMonth.from(today)
    val changes = entriesOf(account)
        .filter { YearMonth.from(it.transaction.date) == month }
        .filter { it.transaction.event !is Event.BalanceCorrection && it.transaction.event !is Event.RunningInstallment }
        .map { it.changeIn(account) }
    return InAndOut(changes.filter { it > 0 }.sum(), -changes.filter { it < 0 }.sum())
}
