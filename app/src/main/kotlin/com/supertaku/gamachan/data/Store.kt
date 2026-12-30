package com.supertaku.gamachan.data

import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Ledger
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.Transaction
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

/** What one save did to an entry, so that Undo can take it back. [before] is null for a new one. */
data class Change(val id: Long, val before: Entry? = null)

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

    /** The accounts and entries, sent again after every change to them. */
    val book: Flow<Book> = database.invalidationTracker.createFlow("accounts", "transactions")
        .map { readBook() }
        .flowOn(Dispatchers.IO)

    fun accounts(): List<AccountRow> = dao.accounts()

    /** Everything [changes] saves through this store, or none of it if any part is refused. */
    fun <T> together(changes: () -> T): T = database.runInTransaction<T> { changes() }

    /** A saved entry as it is now. */
    fun entry(id: Long): Entry = database.runInTransaction<Entry> {
        val row = requireNotNull(dao.transaction(id)) { "That entry is not saved" }
        Entry(row.toTransaction(savedAccounts()), row.note.orEmpty())
    }

    /**
     * Undoes what was just saved: new entries are removed and changed ones put back, all of them or none.
     * Throws [IllegalArgumentException] with the engine's message if it refuses any part.
     */
    fun takeBack(changes: List<Change>, today: LocalDate = LocalDate.now()) = together {
        // The last one saved first, as it may depend on those before it.
        changes.asReversed().forEach { change ->
            val before = change.before
            if (before == null) {
                delete(change.id)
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

    fun delete(id: Long) {
        database.runInTransaction {
            load().delete(id)
            dao.deleteTransaction(id)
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
        Book(accounts, entries, Ledger.load(entries.map { it.transaction }, row().lastTransactionId))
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

    // Categories have names of their own, so they are left out.
    private fun requireFreeName(name: String, except: Long?) {
        val others = dao.accounts().filter { it.kind.countsInNetWorth && it.id != except }.map { it.name }
        nameProblem(others + name)?.let { throw IllegalArgumentException(it.message) }
    }
}
