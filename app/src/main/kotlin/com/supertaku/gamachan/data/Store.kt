package com.supertaku.gamachan.data

import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Ledger
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.Transaction
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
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

    fun accounts(): List<AccountRow> = dao.accounts()

    /** Returns the new account as the engine knows it. There is no way to change its kind later. */
    fun addAccount(
        kind: AccountKind,
        name: String,
        forSpending: Boolean = false,
        dueDay: Int? = null,
        neverFlexible: Boolean = false,
    ): Account {
        require(!forSpending || kind.isMoney) { "Only cash, bank or e-wallet can be for spending" }
        require(dueDay == null || kind == AccountKind.CREDIT_CARD && dueDay in 1..31) {
            "Only a card has a due day, from 1 to 31"
        }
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

    /** A copy of everything recorded. Changing it saves nothing: use [add], [edit] and [delete]. */
    fun ledger(): Ledger = database.runInTransaction<Ledger> { load() }

    fun add(date: LocalDate, event: Event): Transaction = database.runInTransaction<Transaction> {
        val transaction = load().add(date, event)
        dao.insert(savableRow(transaction))
        dao.save(row().copy(lastTransactionId = transaction.id))
        transaction
    }

    fun edit(id: Long, date: LocalDate, event: Event): Transaction = database.runInTransaction<Transaction> {
        val transaction = load().edit(id, date, event)
        dao.update(savableRow(transaction))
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
                if (it.balance != 0L) add(today, Event.OpeningBalance(account, it.balance))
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

    // An event naming an account that is not saved, or with the wrong kind, would stop everything loading.
    private fun savableRow(transaction: Transaction): TransactionRow {
        val row = transaction.toRow()
        require(row.toTransaction(savedAccounts()) == transaction) { "That account is not saved" }
        return row
    }
}
