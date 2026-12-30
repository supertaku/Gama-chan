package com.supertaku.gamachan.data

import com.supertaku.gamachan.cards.openingOf
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Ledger
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.ui.formatPesos
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

data class Settings(
    val paySchedule: PaySchedule,
    val cushion: Long,
    /** The day records started, for `Budget.recordsSince`. Null until setup is finished. */
    val recordsSince: LocalDate?,
    val setupFinished: Boolean,
)

/** An account to make in setup. [balance] is what is in it, or what is owed on a card. */
data class NewAccount(val name: String, val kind: AccountKind, val balance: Long, val forSpending: Boolean)

/**
 * What one save did to an entry, so that Undo can take it back. [before] is null for a new one, and
 * [removed] is true if the save took the entry away.
 */
data class Change(val id: Long, val before: Entry? = null, val removed: Boolean = false)

private data class Category(val name: String, val kind: AccountKind, val neverFlexible: Boolean = false)

private val STARTING_CATEGORIES = listOf(
    Category("Food", AccountKind.EXPENSE),
    Category("Transport", AccountKind.EXPENSE),
    Category("Bills", AccountKind.EXPENSE, neverFlexible = true),
    Category("Home", AccountKind.EXPENSE),
    Category("Family", AccountKind.EXPENSE, neverFlexible = true),
    Category("Health", AccountKind.EXPENSE),
    Category("Shopping", AccountKind.EXPENSE),
    Category("Fun", AccountKind.EXPENSE),
    Category("Salary", AccountKind.INCOME),
)

/**
 * Everything saved. The calls read or write the disk, so keep them off the main thread.
 *
 * Every change to a transaction goes through the engine's [Ledger] inside one database transaction. A
 * change the engine refuses throws [IllegalArgumentException], with a message to show, and writes nothing.
 */
class Store(private val database: GamachanDatabase) {
    private val dao = database.dao()

    val setupFinished: Flow<Boolean> = dao.setupFinished().map { it == true }.distinctUntilChanged()

    /** The accounts, entries and plans, sent again after every change to them. */
    val book: Flow<Book> = database.invalidationTracker
        .createFlow("accounts", "transactions", "settings", "planned", "settled", "paydays", "splits")
        .map { readBook() }
        .flowOn(Dispatchers.IO)

    /** The same as [book], read once. */
    fun snapshot(): Book = readBook()

    fun accounts(): List<AccountRow> = dao.accounts()

    /** Everything [changes] saves through this store, or none of it if any part is refused. */
    fun <T> together(changes: () -> T): T = database.runInTransaction<T> { changes() }

    /** A saved entry as it is now. */
    fun entry(id: Long): Entry = database.runInTransaction<Entry> {
        val row = requireNotNull(dao.transaction(id)) { "That entry is not saved" }
        Entry(row.toTransaction(savedAccounts()), row.note.orEmpty())
    }

    /**
     * Undoes what was just saved: new entries are removed, and changed or removed ones put back, all of them
     * or none.
     * Throws [IllegalArgumentException] with the engine's message if it refuses any part.
     */
    fun takeBack(changes: List<Change>, today: LocalDate = LocalDate.now()) = together {
        // The last one saved first, as it may depend on those before it.
        changes.asReversed().forEach { change ->
            val before = change.before
            if (before == null) {
                delete(change.id)
            } else if (change.removed) {
                // The same id as before: it was given out already, so no new entry can have taken it.
                dao.insert(savableRow(before.transaction, before.note))
            } else {
                edit(change.id, before.transaction.date, before.transaction.event, before.note, today)
            }
        }
    }

    /** Returns the new account as the engine knows it. There is no way to change its kind later. */
    fun addAccount(
        kind: AccountKind,
        name: String,
        forSpending: Boolean = false,
        dueDay: Int? = null,
        neverFlexible: Boolean = false,
    ): Account {
        requireFits(kind, forSpending, dueDay)
        val id = dao.insert(
            AccountRow(
                kind = kind,
                name = name,
                forSpending = forSpending,
                dueDay = dueDay,
                neverFlexible = neverFlexible,
            ),
        )
        return Account(id, kind)
    }

    /**
     * Adds an account from the Accounts tab. [balance] is what is in it, or what is owed on a card, and
     * becomes an opening balance dated [today] unless it is zero.
     */
    fun openAccount(
        kind: AccountKind,
        name: String,
        balance: Long,
        forSpending: Boolean,
        dueDay: Int?,
        today: LocalDate = LocalDate.now(),
    ): Account = database.runInTransaction<Account> {
        requireOwnKind(kind)
        requireFreeName(name, except = null)
        val account = addAccount(kind, name.trim(), forSpending, dueDay)
        if (balance != 0L) add(today, Event.OpeningBalance(account, balance), today = today)
        account
    }

    /**
     * The person with this name on the [kind] side of a loan, added if there is none yet. Someone who lends
     * and borrows has one of each, with the same name.
     */
    fun person(kind: AccountKind, name: String): Account = database.runInTransaction<Account> {
        require(kind.isLoan) { "Only a person on a loan" }
        val wanted = name.trim()
        require(wanted.isNotEmpty()) { "Choose who, or type a name." }
        val rows = dao.accounts()
        val saved = rows.find { it.kind == kind && it.name.trim().equals(wanted, ignoreCase = true) }
        if (saved != null) return@runInTransaction Account(saved.id, saved.kind)
        val taken = rows.any {
            (it.kind.isMoney || it.kind == AccountKind.CREDIT_CARD) && it.name.equals(wanted, ignoreCase = true)
        }
        require(!taken) { "An account already has that name. Give the person another one." }
        addAccount(kind, wanted)
    }

    /** Renames an account or changes its settings. The kind stays: saved events depend on it. */
    fun changeAccount(id: Long, name: String, forSpending: Boolean, dueDay: Int?) {
        database.runInTransaction {
            val old = requireNotNull(dao.accounts().find { it.id == id }) { "That account is not saved" }
            requireOwnKind(old.kind)
            requireFreeName(name, except = id)
            requireFits(old.kind, forSpending, dueDay)
            dao.update(old.copy(name = name.trim(), forSpending = forSpending, dueDay = dueDay))
        }
    }

    /** A copy of everything recorded. Changing it saves nothing: use [add], [edit] and [delete]. */
    fun ledger(): Ledger = database.runInTransaction<Ledger> { load() }

    /** Entries are for what has happened, so a date after [today] is refused. */
    fun add(date: LocalDate, event: Event, note: String = "", today: LocalDate = LocalDate.now()): Transaction =
        database.runInTransaction<Transaction> {
            requireNotLater(date, today)
            val transaction = load().add(date, event)
            dao.insert(savableRow(transaction, note))
            dao.save(row().copy(lastTransactionId = transaction.id))
            transaction
        }

    /** [note] replaces the old one, so pass the old one to keep it. */
    fun edit(id: Long, date: LocalDate, event: Event, note: String, today: LocalDate = LocalDate.now()): Transaction =
        database.runInTransaction<Transaction> {
            requireNotLater(date, today)
            val transaction = load().edit(id, date, event)
            dao.update(savableRow(transaction, note))
            transaction
        }

    /** Also forgets whatever this entry confirmed, so that bill or payday is waiting again. */
    fun delete(id: Long) {
        database.runInTransaction {
            load().delete(id)
            dao.deleteTransaction(id)
            dao.unsettle(id)
            dao.unconfirm(id)
            dao.deleteSplit(id)
        }
    }

    /**
     * Takes [by] off a card's opening balance, for a running installment that was already counted in it. An
     * opening balance that comes to nothing is removed. It never goes below zero.
     */
    fun lowerOpening(cardId: Long, by: Long, today: LocalDate = LocalDate.now()): Change =
        database.runInTransaction<Change> {
            val id = requireNotNull(load().openingOf(cardId)) { "This card has no opening balance to lower." }.id
            val before = entry(id)
            val opening = before.transaction.event as Event.OpeningBalance
            require(by <= opening.amount) {
                "The opening balance is only ${formatPesos(opening.amount)}. It cannot go below zero."
            }
            val removed = by == opening.amount
            if (removed) {
                delete(id)
            } else {
                edit(id, before.transaction.date, opening.copy(amount = opening.amount - by), before.note, today)
            }
            Change(id, before, removed)
        }

    fun plans(): Plans = database.runInTransaction<Plans> {
        Plans(dao.planned(), dao.settled(), dao.paydays(), dao.lastSplit())
    }

    /** Adds a planned item, or changes the one with the same id. Returns its id. */
    fun savePlanned(item: PlannedRow): Long = database.runInTransaction<Long> {
        // A repayment left without a name is named after the person.
        val lender = item.lenderId?.let { id -> dao.accounts().find { it.id == id }?.name }
        val row = item.copy(name = item.name.trim().ifEmpty { lender?.let { "Repay $it" }.orEmpty() })
        requireUsable(row)
        if (row.id == 0L) {
            dao.insert(row)
        } else {
            val old = requireNotNull(dao.plannedItem(row.id)) { "That bill is not saved" }
            dao.update(row)
            // With a new date it starts over, so skips from then on no longer mean anything.
            if (old.firstDue != row.firstDue) dao.deleteSkips(row.id, row.firstDue)
            row.id
        }
    }

    /** Payments already made stay, so they are still known to have been for a bill. */
    fun deletePlanned(id: Long) {
        database.runInTransaction {
            dao.deletePlanned(id)
            dao.deleteSkips(id, Long.MIN_VALUE)
        }
    }

    /**
     * Records that the payment due on [due] was made: saves the entry and marks that date paid, or neither.
     * [date] is when the money moved, so today for a bill paid early. Returns null, saving nothing, if
     * that date was already paid or skipped.
     */
    fun confirmPlanned(
        plannedId: Long,
        due: LocalDate,
        date: LocalDate,
        event: Event,
        note: String,
        today: LocalDate = LocalDate.now(),
    ): Change? = database.runInTransaction<Change?> {
        val item = requireNotNull(dao.plannedItem(plannedId)) { "That bill is not saved" }
        if (isSettled(plannedId, due)) return@runInTransaction null
        requirePays(item, event)
        val transaction = add(date, event, note, today)
        dao.save(SettledRow(plannedId, due.toEpochDay(), transaction.id))
        Change(transaction.id)
    }

    /** Passes over one due date without recording any spending. */
    fun skipPlanned(plannedId: Long, due: LocalDate) {
        database.runInTransaction {
            if (dao.plannedItem(plannedId) == null || isSettled(plannedId, due)) return@runInTransaction
            dao.save(SettledRow(plannedId, due.toEpochDay()))
        }
    }

    /** Moves the payday the schedule puts on [scheduled]. A null [to] puts it back on its usual date. */
    fun changePayday(scheduled: LocalDate, to: LocalDate?) {
        database.runInTransaction {
            val old = dao.payday(scheduled.toEpochDay()) ?: PaydayRow(scheduled.toEpochDay())
            val next = old.copy(changedTo = to?.toEpochDay())
            if (next.changedTo == null && next.transactionId == null) {
                dao.deletePayday(next.scheduled)
            } else {
                dao.save(next)
            }
        }
    }

    /** A date the owner expects irregular pay on. */
    fun addPayDate(date: LocalDate) = changePayDates { it + date }

    /** Takes a date of irregular pay away. One whose money was confirmed stays. */
    fun removePayDate(date: LocalDate) {
        database.runInTransaction {
            require(dao.payday(date.toEpochDay())?.transactionId == null) { "That payday is already confirmed" }
            changePayDates { it - date }
            dao.deletePayday(date.toEpochDay())
        }
    }

    /**
     * Records that the money of the payday on [scheduled] arrived: saves the income and links the two, or
     * neither. Returns null, saving nothing, if that payday was already confirmed.
     */
    fun confirmPayday(
        scheduled: LocalDate,
        date: LocalDate,
        event: Event,
        note: String,
        today: LocalDate = LocalDate.now(),
    ): Change? = database.runInTransaction<Change?> {
        require(event is Event.Income) { "A payday is confirmed with money received" }
        val old = dao.payday(scheduled.toEpochDay())
        val confirmedBy = old?.transactionId
        if (confirmedBy != null && dao.transaction(confirmedBy) != null) return@runInTransaction null
        val transaction = add(date, event, note, today)
        dao.save((old ?: PaydayRow(scheduled.toEpochDay())).copy(transactionId = transaction.id))
        Change(transaction.id)
    }

    /** Remembers how a payday's money was split. It moves no money. */
    fun saveSplit(split: SplitRow) {
        database.runInTransaction {
            require(dao.transaction(split.transactionId) != null) { "That entry is not saved" }
            require(split.bills >= 0 && split.family >= 0 && split.savings >= 0 && split.spending >= 0) {
                "No part of the split can be below zero"
            }
            dao.save(split)
        }
    }

    fun settings(): Settings = row().let {
        Settings(
            paySchedule = PayScheduleText.read(it.paySchedule),
            cushion = it.cushion,
            recordsSince = it.recordsSince?.let(LocalDate::ofEpochDay),
            setupFinished = it.setupFinished,
        )
    }

    /**
     * Saves everything first-run setup asked for, or nothing. Does nothing if setup is already finished,
     * so a second tap cannot add the accounts twice.
     */
    fun finishSetup(accounts: List<NewAccount>, paySchedule: PaySchedule, today: LocalDate) {
        database.runInTransaction {
            if (row().setupFinished) return@runInTransaction
            STARTING_CATEGORIES.forEach {
                addAccount(it.kind, it.name, neverFlexible = it.neverFlexible)
            }
            accounts.forEach {
                val account = addAccount(it.kind, it.name, forSpending = it.forSpending)
                if (it.balance != 0L) add(today, Event.OpeningBalance(account, it.balance), today = today)
            }
            dao.save(
                row().copy(
                    paySchedule = PayScheduleText.write(paySchedule),
                    recordsSince = today.toEpochDay(),
                    setupFinished = true,
                ),
            )
        }
    }

    private fun row() = dao.settings() ?: SettingsRow()

    private fun savedAccounts() = dao.accounts().associate { it.id to Account(it.id, it.kind) }

    private fun load(): Ledger {
        val accounts = savedAccounts()
        return Ledger.load(dao.transactions().map { it.toTransaction(accounts) }, row().lastTransactionId)
    }

    // One database transaction, so no entry can name an account that is missing from the list.
    private fun readBook(): Book = database.runInTransaction<Book> {
        val accounts = dao.accounts()
        val byId = accounts.associate { it.id to Account(it.id, it.kind) }
        val entries = dao.transactions().map { Entry(it.toTransaction(byId), it.note.orEmpty()) }
        val ledger = Ledger.load(entries.map { it.transaction }, row().lastTransactionId)
        Book(accounts, entries, ledger, settings(), plans())
    }

    // Skipped, or paid by an entry that is still there.
    private fun isSettled(plannedId: Long, due: LocalDate): Boolean {
        val row = dao.settledItem(plannedId, due.toEpochDay()) ?: return false
        val paidBy = row.transactionId ?: return true
        return dao.transaction(paidBy) != null
    }

    // The same rules the engine has for the event that paying it will record.
    private fun requireUsable(item: PlannedRow) {
        require(item.name.isNotEmpty()) { "Give it a name." }
        require(item.repeats in REPEAT_CODES) { "Choose how often it repeats." }
        val event = item.event(savedAccounts())
        // With nothing owed there would be nothing to take off safe to spend.
        if (event is Event.Repay) {
            require(load().balance(event.lender) < 0) { "Nothing is owed to them. Record the loan first." }
        }
    }

    // The entry has to be the kind of payment that was planned, or something else would mark the bill paid.
    private fun requirePays(item: PlannedRow, event: Event) {
        if (item.lenderId != null) {
            require(event is Event.Repay && event.lender.id == item.lenderId) {
                "This one is a repayment to that person"
            }
        } else if (item.cardId != null) {
            require(event is Event.CardPayment && event.card.id == item.cardId) {
                "This one is a payment to its card"
            }
        } else {
            require(event is Event.Expense || event is Event.CardPurchase) { "A bill is paid as an expense" }
        }
    }

    private fun changePayDates(change: (Set<LocalDate>) -> Set<LocalDate>) {
        database.runInTransaction {
            val settings = row()
            val schedule = PayScheduleText.read(settings.paySchedule)
            require(schedule is PaySchedule.Irregular) { "Only irregular pay has dates of its own" }
            val next = PaySchedule.Irregular(change(schedule.dates))
            dao.save(settings.copy(paySchedule = PayScheduleText.write(next)))
        }
    }

    // An event naming an account that is not saved, or with the wrong kind, would stop everything loading.
    private fun savableRow(transaction: Transaction, note: String): TransactionRow {
        val row = transaction.toRow(note.trim().ifEmpty { null })
        require(row.toTransaction(savedAccounts()) == transaction) { "That account is not saved" }
        return row
    }

    private fun requireNotLater(date: LocalDate, today: LocalDate) =
        require(date <= today) { "The date cannot be in the future" }

    private fun requireFits(kind: AccountKind, forSpending: Boolean, dueDay: Int?) {
        require(!forSpending || kind.isMoney) { "Only cash, bank or e-wallet can be for spending" }
        require(dueDay == null || kind == AccountKind.CREDIT_CARD && dueDay in 1..31) {
            "Only a card has a due day, from 1 to 31"
        }
    }

    private fun requireOwnKind(kind: AccountKind) =
        require(kind.isMoney || kind == AccountKind.CREDIT_CARD) { "Only cash, bank, e-wallet or a card" }

    // Categories have names of their own, so they are left out. So is a person no entry or plan is about.
    private fun requireFreeName(name: String, except: Long?) {
        val used = buildSet {
            dao.transactions().forEach {
                add(it.accountId)
                it.otherId?.let { other -> add(other) }
            }
            dao.planned().forEach { it.lenderId?.let { lender -> add(lender) } }
        }
        val (people, others) = dao.accounts()
            .filter { it.kind.countsInNetWorth && it.id != except }
            .partition { it.kind.isLoan }
        nameProblem(others.map { it.name } + name)?.let { throw IllegalArgumentException(it.message) }
        require(people.none { it.id in used && it.name.trim().equals(name.trim(), ignoreCase = true) }) {
            "Someone on your loans has that name. Give the account another one."
        }
    }
}
