package com.supertaku.gamachan.data

import com.supertaku.gamachan.accounts.canDelete
import com.supertaku.gamachan.accounts.kindsFor
import com.supertaku.gamachan.accounts.leftIn
import com.supertaku.gamachan.accounts.startOf
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.ui.formatPesos
import java.time.LocalDate

// What the store saves: accounts and people.

/** Returns the new account as the engine knows it. */
fun Store.addAccount(
    kind: AccountKind,
    name: String,
    forSpending: Boolean = false,
    dueDay: Int? = null,
    neverFlexible: Boolean = false,
    starter: String? = null,
): Account {
    requireFits(kind, forSpending, dueDay)
    val id = dao.insert(
        AccountRow(
            kind = kind,
            name = name,
            forSpending = forSpending,
            dueDay = dueDay,
            neverFlexible = neverFlexible,
            starter = starter,
        ),
    )
    return Account(id, kind)
}

/**
 * Adds an account from the Accounts tab. [balance] is what is in it, or what is owed on a card, and
 * becomes an opening balance dated [today] unless it is zero.
 * The salary goes into the first account with money, and a goal without an account into the first that is kept out of
 * spending. The owner sees both and can change them.
 */
fun Store.openAccount(
    kind: AccountKind,
    name: String,
    balance: Long,
    forSpending: Boolean,
    dueDay: Int?,
    today: LocalDate = LocalDate.now(),
): Account = database.runInTransaction<Account> {
    requireOwnKind(kind)
    requireFreeName(name, except = null)
    val isFirst = dao.accounts().none { it.kind.isMoney && !it.hidden }
    val account = addAccount(kind, name.trim(), forSpending, dueDay)
    if (kind.isMoney) {
        if (isFirst) dao.save(row().copy(payAccountId = account.id))
        if (!forSpending) {
            dao.goals().filter { it.accountId == null && it.finishedOn == null }.forEach { dao.update(it.copy(accountId = account.id)) }
        }
    }
    if (balance != 0L) add(today, Event.OpeningBalance(account, balance), today = today)
    account
}

/**
 * The person with this name on the [kind] side of a loan, added if there is none yet. Someone who lends
 * and borrows has one of each, with the same name.
 */
fun Store.person(kind: AccountKind, name: String): Account = database.runInTransaction<Account> {
    require(kind.isLoan) { "Only a person on a loan" }
    val wanted = name.trim()
    demand(wanted.isNotEmpty(), Spot.PERSON) { "Choose who, or type a name." }
    val rows = dao.accounts()
    val saved = rows.find { it.kind == kind && it.isNamed(wanted) }
    if (saved != null) return@runInTransaction Account(saved.id, saved.kind)
    requireNoAccountNamed(wanted, rows)
    addAccount(kind, wanted)
}

/**
 * Gives the person with this [id] another name, by the rules of [person]. Someone who lends and borrows is
 * renamed on both sides. The name of somebody else on the same side is refused: they would become one.
 */
fun Store.renamePerson(id: Long, name: String) {
    database.runInTransaction {
        val rows = dao.accounts()
        val person = requireNotNull(rows.find { it.id == id && it.kind.isLoan }) { "That person is not saved" }
        val wanted = name.trim()
        demand(wanted.isNotEmpty(), Spot.NAME) { "Type a name." }
        requireNoAccountNamed(wanted, rows)


        val people = rows.filter { it.kind.isLoan }
        val same = people.filter { it.isNamed(person.name) }
        val others = people.filter { other ->
            other.isNamed(wanted) && same.none { it.id == other.id } && same.any { it.kind == other.kind }
        }
        val used = usedIds()
        demand(others.none { it.id in used }, Spot.NAME) { "Someone on your loans already has that name." }
        // Nobody sees a person left over from an entry that was undone. They take the name given up.
        others.forEach { dao.update(it.copy(name = person.name)) }
        same.forEach { dao.update(it.copy(name = wanted)) }
    }
}

/**
 * Renames an account or changes its settings. Without a [kind] it keeps its own. What can be picked is in [kindsFor],
 * because saved entries are about money or about a card.
 */
fun Store.changeAccount(id: Long, name: String, forSpending: Boolean, dueDay: Int?, kind: AccountKind? = null) {
    database.runInTransaction {
        val old = requireNotNull(dao.accounts().find { it.id == id }) { "That account is not saved" }
        requireOwnKind(old.kind)
        requireFreeName(name, except = id)
        val now = kind ?: old.kind
        require(now == old.kind || now in readBook().kindsFor(old)) { "This account has entries, so it cannot be that type." }
        requireFits(now, forSpending, dueDay)
        // A salary cannot go onto a card. The next payday asks where it goes.
        if (!now.isMoney && row().payAccountId == id) dao.save(row().copy(payAccountId = null))
        dao.update(old.copy(kind = now, name = name.trim(), forSpending = forSpending, dueDay = dueDay))
    }
}

/**
 * Deletes an account nothing was recorded or planned with. What it started with goes too.
 */
fun Store.deleteAccount(id: Long) {
    database.runInTransaction {
        val row = ownAccount(id)
        val book = readBook()
        require(book.canDelete(row)) { "This account has entries. Close it instead." }
        requireAnotherOpen(row)
        book.startOf(id)?.let { delete(it.transaction.id) }
        if (row().payAccountId == id) dao.save(row().copy(payAccountId = null))
        dao.deleteAccount(id)
    }
}

/**
 * Closes an account: it is no longer offered or listed, and its entries stay and keep its name. The money
 * left in it, its bills and what goals have in it go to the account [toId], which is needed only when there
 * is any of that. A card has to be paid first.
 */
fun Store.closeAccount(id: Long, toId: Long?, today: LocalDate = LocalDate.now()) {
    database.runInTransaction {
        val row = ownAccount(id)
        require(!row.hidden) { "That account is closed already." }
        requireAnotherOpen(row)
        val account = Account(row.id, row.kind)
        val balance = load().balance(account)
        if (row.kind.isCard) {
            require(balance >= 0) { "${formatPesos(-balance)} is still owed on it. Pay that first." }
            require(balance == 0L) { "It was paid ${formatPesos(balance)} too much. Fix its balance first." }
        } else {
            require(balance >= 0) { "It is below zero. Fix its balance first." }
        }
        if (readBook().leftIn(row, today).any) {
            val target = ownAccount(requireNotNull(toId) { "Choose where what is left in it goes." })
            require(target.id != id && !target.hidden && target.kind.isMoney) { "Choose another account." }
            val to = Account(target.id, target.kind)
            val transfer = if (balance > 0) {
                add(today, Event.Transfer(account, to, balance), "Closed ${row.name}", today)
            } else {
                null
            }
            dao.goals().filter { it.accountId == id }.forEach { dao.update(it.copy(accountId = target.id)) }
            dao.goals().filter { it.finishedOn == null }.forEach { goal ->
                val held = held(goal.id, id, except = null)
                if (held > 0) {
                    saveGoalMove(
                        GoalMoveRow(
                            goalId = goal.id,
                            date = today.toEpochDay(),
                            amount = held,
                            fromId = id,
                            toId = target.id,
                            transactionId = transfer?.id,
                        ),
                    )
                }
            }
            dao.billMoney().filter { it.accountId == id }.forEach { dao.update(it.copy(accountId = target.id)) }
            dao.planned().filter { it.accountId == id }.forEach { dao.update(it.copy(accountId = target.id)) }
        }
        // A payment planned to a card that is closed is for nothing.
        dao.planned().filter { it.cardId == id }.forEach { deletePlanned(it.id) }
        // The pay goes on into where the rest went. With nothing left in it, the next payday asks.
        if (row().payAccountId == id) dao.save(row().copy(payAccountId = toId?.takeIf { it != id }))
        dao.update(row.copy(hidden = true))
    }
}

/** Opens a closed account again, as it was left. */
fun Store.reopenAccount(id: Long) {
    database.runInTransaction { dao.update(ownAccount(id).copy(hidden = false)) }
}

private fun Store.ownAccount(id: Long): AccountRow {
    val row = requireNotNull(dao.accounts().find { it.id == id }) { "That account is not saved" }
    requireOwnKind(row.kind)
    return row
}

// Every entry needs an account with money.
private fun Store.requireAnotherOpen(row: AccountRow) =
    require(!row.kind.isMoney || dao.accounts().any { it.kind.isMoney && !it.hidden && it.id != row.id }) {
        "Keep at least one account. Add another one first."
    }

internal fun Store.moneyAccount(id: Long): Account {
    val row = requireNotNull(dao.accounts().find { it.id == id }) { "Choose an account." }
    require(row.kind.isMoney) { "Money can only be set aside in cash, a bank or an e-wallet." }
    return Account(row.id, row.kind)
}

private fun Store.requireFits(kind: AccountKind, forSpending: Boolean, dueDay: Int?) {
    require(!forSpending || kind.isMoney) { "Only cash, bank or e-wallet can be for spending" }
    require(dueDay == null || kind.isCard && dueDay in 1..31) {
        "Only a card or pay later has a due day, from 1 to 31"
    }
}

private fun Store.requireOwnKind(kind: AccountKind) =
    require(kind.isMoney || kind.isCard) { "Only cash, bank, e-wallet, a card or pay later" }

internal fun AccountRow.isNamed(name: String): Boolean =
    this.name.trim().equals(name.trim(), ignoreCase = true)

private fun Store.requireNoAccountNamed(name: String, rows: List<AccountRow>) =
    demand(rows.none { (it.kind.isMoney || it.kind.isCard) && it.isNamed(name) }, Spot.PERSON) {
        "An account already has that name. Give the person another one."
    }

// The accounts and people that some entry or plan is about.
private fun Store.usedIds(): Set<Long> = buildSet {
    dao.transactions().forEach {
        add(it.accountId)
        it.otherId?.let { other -> add(other) }
    }
    dao.planned().forEach { it.lenderId?.let { lender -> add(lender) } }
}

// Categories have names of their own, so they are left out. So is a person no entry or plan is about.
private fun Store.requireFreeName(name: String, except: Long?) {
    val used = usedIds()
    val (people, others) = dao.accounts()
        .filter { it.kind.countsInNetWorth && it.id != except }
        .partition { it.kind.isLoan }
    nameProblem(others.map { it.name } + name)?.let { throw Refused(Spot.NAME, it.message) }
    demand(people.none { it.id in used && it.name.trim().equals(name.trim(), ignoreCase = true) }, Spot.NAME) {
        "Someone on your loans has that name. Give the account another one."
    }
}
