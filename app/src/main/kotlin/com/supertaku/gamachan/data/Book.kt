package com.supertaku.gamachan.data

import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.Ledger
import com.supertaku.gamachan.engine.Transaction

/** A recorded transaction and the note typed with it. The engine never sees the note. */
data class Entry(val transaction: Transaction, val note: String = "")

/** Everything a screen shows, read in one go so that no part of it is older than another. */
class Book(val accounts: List<AccountRow>, val entries: List<Entry>, val ledger: Ledger) {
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
