package com.supertaku.gamachan.accounts

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.goals.GoalState
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.history.named
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.billMoney
import com.supertaku.gamachan.plan.openDues
import java.time.LocalDate

// Plain rules for deleting and closing an account: nothing here saves anything.

/** The entry that says what an account, or a loan from before the app, started with. */
fun Book.startOf(accountId: Long): Entry? = entries.find {
    val event = it.transaction.event
    event is Event.OpeningBalance && event.account.id == accountId
}

/** Whether nothing was ever recorded or planned with an account, but for what it started with. */
fun Book.canDelete(account: AccountRow): Boolean =
    entries.none { entry ->
        entry.transaction.event !is Event.OpeningBalance && entry.transaction.event.named().any { it.id == account.id }
    } &&
        plans.planned.none { it.accountId == account.id || it.cardId == account.id } &&
        plans.goalMoves.none { it.fromId == account.id || it.toId == account.id } &&
        plans.billMoney.none { it.accountId == account.id } &&
        plans.goals.none { it.accountId == account.id }

/**
 * The kinds an account can be changed to, its own among them. Money stays money and a card stays a card, as its entries
 * are of that sort. One that nothing was recorded with can be any kind.
 */
fun Book.kindsFor(account: AccountRow): List<AccountKind> =
    AccountKind.entries.filter { it.isMoney || it.isCard }
        .filter { it.isCard == account.kind.isCard || canDelete(account) && hasAnotherOpen(account) }

// Every entry needs an account with money, so the last one stays one.
private fun Book.hasAnotherOpen(account: AccountRow): Boolean =
    account.kind.isCard || accounts.any { it.kind.isMoney && !it.hidden && it.id != account.id }

/** What has to go to another account when one is closed. */
data class LeftIn(
    /** The money left in it. */
    val money: Long,
    /** The names of the bills still paid from it, or with money set aside in it. */
    val bills: List<String>,
    /** The open goals that are kept in it, or have money in it. */
    val goals: List<GoalState>,
) {
    val any: Boolean get() = money > 0 || bills.isNotEmpty() || goals.isNotEmpty()
}

fun Book.leftIn(account: AccountRow, today: LocalDate): LeftIn {
    val keptFor = billMoney().values.flatten().filter { it.accountId == account.id }.map { it.plannedId }.toSet()
    return LeftIn(
        money = maxOf(0L, balance(account)),
        bills = openDues(today.plusDays(FAR_DAYS)).map { it.item }.distinctBy { it.id }
            .filter { it.accountId == account.id || it.id in keptFor }.map { it.name },
        goals = goals().filter { it.open && (it.goal.accountId == account.id || account.id in it.held) },
    )
}
