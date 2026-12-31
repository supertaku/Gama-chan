package com.supertaku.gamachan.data

import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Ledger
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SystemAccounts
import com.supertaku.gamachan.engine.Transaction

/** A recorded transaction and the note typed with it. The engine never sees the note. */
data class Entry(val transaction: Transaction, val note: String = "")

/** What is planned and what became of it, as saved. */
data class Plans(
    val planned: List<PlannedRow> = emptyList(),
    val settled: List<SettledRow> = emptyList(),
    val paydays: List<PaydayRow> = emptyList(),
    val budgets: List<BudgetRow> = emptyList(),
    val goals: List<GoalRow> = emptyList(),
    val goalMoves: List<GoalMoveRow> = emptyList(),
    val goalPaydays: List<GoalPaydayRow> = emptyList(),
)

/** What the app adds by itself and the owner can give another name. [accountId] is its account in the engine. */
enum class OwnName(val accountId: Long) {
    FEES(SystemAccounts.FEES.id),
    INTEREST(SystemAccounts.INTEREST.id),
    UNTRACKED(SystemAccounts.UNTRACKED_SPENDING.id),
}

/** Everything a screen shows, read in one go so that no part of it is older than another. */
class Book(
    val accounts: List<AccountRow>,
    val entries: List<Entry>,
    val ledger: Ledger,
    val settings: Settings = Settings(PaySchedule.DEFAULT, 500_00, recordsSince = null, setupFinished = false),
    val plans: Plans = Plans(),
) {
    /** What the owner did: every entry but what an account or a loan started with, which is on its own page. */
    val done: List<Entry> by lazy { entries.filter { it.transaction.event !is Event.OpeningBalance } }

    fun balance(account: AccountRow): Long = ledger.balance(Account(account.id, account.kind))
}

/** Why account names cannot be used. Setup and the Accounts tab follow the same rules. */
enum class NameProblem(val message: String) {
    BLANK("Give every account a name."),
    REPEATED("Give each account a different name."),
}

/** Outer spaces and case do not tell two names apart. */
fun nameProblem(names: List<String>): NameProblem? {
    val plain = names.map { it.trim().lowercase() }
    return when {
        plain.any { it.isEmpty() } -> NameProblem.BLANK
        plain.distinct().size != plain.size -> NameProblem.REPEATED
        else -> null
    }
}
