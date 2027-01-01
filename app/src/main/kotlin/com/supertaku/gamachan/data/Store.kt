package com.supertaku.gamachan.data

import com.supertaku.gamachan.cards.openingOf
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Ledger
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.mascot.MascotMemory
import com.supertaku.gamachan.mascot.MascotSize
import com.supertaku.gamachan.ui.formatPesos
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * Everything saved. The calls read or write the disk, so keep them off the main thread.
 *
 * Every change to a transaction goes through the engine's [Ledger] inside one database transaction. A
 * change the engine refuses throws [IllegalArgumentException], with a message to show, and writes nothing.
 */
class Store(internal val database: GamachanDatabase) {
    internal val dao = database.dao()

    val gate: Flow<Gate> = dao.settingsChanges()
        .map {
            Gate(
                setupFinished = it?.setupFinished == true,
                lastBackupOn = it?.lastBackupOn?.let(LocalDate::ofEpochDay),
                appLock = it?.appLock == true,
                hideAmounts = it?.hideAmounts == true,
            )
        }
        .distinctUntilChanged()

    /** The accounts, entries and plans, sent again after every change to them. */
    val book: Flow<Book> = database.invalidationTracker
        .createFlow(
            "accounts", "transactions", "settings", "planned", "settled", "paydays", "budgets", "goals",
            "goal_moves", "goal_paydays", "bill_money",
        )
        .map { readBook() }
        .flowOn(Dispatchers.IO)

    /** The same as [book], read once. */
    fun snapshot(): Book = readBook()

    fun accounts(): List<AccountRow> = dao.accounts()

    // Only read and set inside of a transaction, and there is one of those at a time.
    private var watched = false

    /**
     * Everything [changes] saves through this store, or none of it if any part is refused. Cash, a bank or an e-wallet
     * is never left below zero by it. One that already was, from an older version, may stay but goes no lower.
     */
    fun <T> together(changes: () -> T): T = database.runInTransaction<T> {
        if (watched) return@runInTransaction changes()
        watched = true
        try {
            val before = moneyIn()
            changes().also { requireEnoughMoney(before) }
        } finally {
            watched = false
        }
    }

    private fun moneyIn(): Map<Long, Long> {
        val ledger = load()
        return savedAccounts().values.filter { it.kind.isMoney }.associate { it.id to ledger.balance(it) }
    }

    private fun requireEnoughMoney(before: Map<Long, Long>) {
        val (id, balance) = moneyIn().entries
            .firstOrNull { (id, now) -> now < 0 && now < (before[id] ?: 0L) } ?: return
        val name = dao.accounts().first { it.id == id }.name
        throw Refused(
            Spot.ACCOUNT,
            "$name does not have enough. ${formatPesos(-balance)} more is needed. " +
                "Pick another account, or fix its balance first.",
            quietly = "$name does not have enough. Pick another account.",
        )
    }

    /** A saved entry as it is now. */
    fun entry(id: Long): Entry = database.runInTransaction<Entry> {
        val row = requireNotNull(dao.transaction(id)) { "That entry is not saved" }
        row.toEntry(savedAccounts())
    }

    /**
     * Undoes what was just saved: new entries are removed, and changed or removed ones put back, all of them
     * or none. Budgets and goal money go back to what they were.
     * Throws [IllegalArgumentException] with a message if any part is refused.
     */
    fun takeBack(changes: List<Undoable>, today: LocalDate = LocalDate.now()) = together {
        val (corrections, others) = changes.partition { it.lowersCorrection() }
        // The last one saved first, as it may depend on those before it.
        (corrections + others).asReversed().forEach { change ->
            when (change) {
                is Change -> takeBack(change, today)
                is EntryRemoval -> putBack(change)
                is BudgetChange -> putBudget(change.id, change.before)
                is GoalChange -> {
                    dao.deleteGoalMove(change.moveId)
                    dao.deletePaydaysOfMove(change.moveId)
                }
                is GoalMoved -> {
                    dao.deleteGoalMove(change.intoId)
                    dao.deleteGoalMove(change.outId)
                }
                is GoalSkipped -> dao.deleteGoalSkips(change.goalId, change.scheduled)
                is GoalRemoval -> {
                    dao.insert(change.goal)
                    change.moves.forEach { dao.insert(it) }
                    change.paydays.forEach { dao.save(it) }
                }
                is BillMoneyChange -> dao.deleteBillMoney(change.id)
                is BillAmountChange -> dao.plannedItem(change.plannedId)?.let {
                    dao.update(it.copy(actualDue = change.due, actualAmount = change.amount))
                }
                is BillMoneyTaken -> change.rows.forEach { dao.insert(it) }
                is PlannedSkipped -> dao.deleteSkip(change.plannedId, change.due)
                is PaidAlready -> dao.deleteSkip(change.plannedId, change.due)
                is DueAgain -> dao.save(change.row)
                is PlannedRemoval -> {
                    dao.insert(change.item)
                    change.skips.forEach { dao.save(it) }
                    change.money.forEach { dao.insert(it) }
                }
                is Tied -> {
                    dao.unsettle(change.entryId)
                    dao.unconfirm(change.entryId)
                }
                is Marked -> dao.save(
                    row().copy(coinsAskedOn = change.coinsAskedOn, gapAnsweredOn = change.gapAnsweredOn),
                )
            }
        }
        requireGoalsHold()
    }

    // Undone last, once what they were lowered for is gone.
    private fun Undoable.lowersCorrection() =
        (this as? Change)?.before?.transaction?.event is Event.BalanceCorrection

    private fun takeBack(change: Change, today: LocalDate) {
        val before = change.before
        if (before == null) {
            delete(change.id)
        } else if (change.removed) {
            // The same id as before: it was given out already, so no new entry can have taken it.
            insertAgain(before)
        } else {
            edit(change.id, before.transaction.date, before.transaction.event, before.note, today, before.budgetId)
        }
    }

    // An entry with the id it had. Loading it all afterwards asks the engine whether it still fits.
    private fun insertAgain(entry: Entry, paidWith: Long? = null) {
        dao.insert(savableRow(entry.transaction, entry.note, entry.budgetId, paidWith))
        load().requireAllLoansHold()
    }

    private fun putBack(removal: EntryRemoval) {
        insertAgain(removal.entry, removal.paidWith)
        removal.settled.forEach { dao.save(it) }
        removal.paydays.forEach { dao.save(it) }
        removal.goalMoves.forEach { dao.insert(it) }
        removal.goalPaydays.forEach { dao.save(it) }
        removal.billMoney.forEach { dao.insert(it) }
        removal.parts.forEach { putBack(it) }
    }

    /** A copy of everything recorded. Changing it saves nothing: use [add], [edit] and [delete]. */
    fun ledger(): Ledger = database.runInTransaction<Ledger> { load() }

    /**
     * Entries are for what has happened, so a date after [today] is refused. [budgetId] is the budget it was said to
     * count in, or [NO_BUDGET], and null when that was not asked. [paidWith] is the pay a transfer is saved with.
     */
    fun add(
        date: LocalDate,
        event: Event,
        note: String = "",
        today: LocalDate = LocalDate.now(),
        budgetId: Long? = null,
        paidWith: Long? = null,
    ): Transaction = together {
        requireNotLater(date, today)
        val transaction = load().add(date, event)
        dao.insert(savableRow(transaction, note, budgetId, paidWith))
        dao.save(row().copy(lastTransactionId = transaction.id))
        transaction
    }

    /** [note] and [budgetId] replace the old ones, so pass those to keep them. */
    fun edit(
        id: Long,
        date: LocalDate,
        event: Event,
        note: String,
        today: LocalDate = LocalDate.now(),
        budgetId: Long? = null,
    ): Transaction = together {
        requireNotLater(date, today)
        val before = entry(id).transaction.event
        require(before !is Event.Income || event is Event.Income && event.to == before.to || dao.savedWith(id).isEmpty()) {
            "Part of this pay went on to other accounts. Delete it, then confirm the payday again."
        }
        val transaction = load().edit(id, date, event)
        dao.update(savableRow(transaction, note, budgetId, dao.transaction(id)?.paidWith))
        followed(transaction, before)
        requireGoalsHold()
        transaction
    }

    /**
     * Also forgets whatever this entry confirmed, so that bill or payday is waiting again, and the money set aside
     * for goals and bills that was saved with it. With pay go the transfers that split it over the accounts.
     */
    fun delete(id: Long): EntryRemoval = together {
        val parts = dao.savedWith(id).map { delete(it) }
        val plans = plans()
        val removal = EntryRemoval(
            entry = entry(id),
            settled = plans.settled.filter { it.transactionId == id },
            paydays = plans.paydays.filter { it.transactionId == id },
            goalMoves = plans.goalMoves.filter { it.transactionId == id },
            goalPaydays = plans.goalPaydays.filter { it.transactionId == id },
            billMoney = plans.billMoney.filter { it.transactionId == id },
            parts = parts,
            paidWith = dao.transaction(id)?.paidWith,
        )
        load().delete(id)
        dao.deleteTransaction(id)
        dao.unsettle(id)
        dao.unconfirm(id)
        dao.deleteMovesOfEntry(id)
        dao.deletePaydaysOfEntry(id)
        dao.deleteBillMoneyOfEntry(id)
        requireGoalsHold()
        removal
    }

    /**
     * Gives back to each balance correction, by id, what it had counted that is now recorded as an entry: the
     * amounts for one are added up, and a correction that comes to nothing is removed.
     */
    fun lowerCorrections(counted: List<Pair<Long, Long>>, today: LocalDate = LocalDate.now()): List<Change> =
        together {
            counted.groupBy({ it.first }, { it.second }).map { (id, amounts) ->
                val before = entry(id)
                val correction = requireNotNull(before.transaction.event as? Event.BalanceCorrection) {
                    "That is not a balance correction."
                }
                val change = amounts.fold(correction.change, Math::addExact)
                if (change == 0L) {
                    delete(id)
                    Change(id, before, removed = true)
                } else {
                    val lowered = Event.BalanceCorrection(correction.account, change)
                    edit(id, before.transaction.date, lowered, before.note, today)
                    Change(id, before)
                }
            }
        }

    /**
     * Takes [by] off a card's opening balance, for a running installment that was already counted in it. An
     * opening balance that comes to nothing is removed. It never goes below zero.
     */
    fun lowerOpening(cardId: Long, by: Long, today: LocalDate = LocalDate.now()): Change =
        together {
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
        Plans(
            dao.planned(),
            dao.settled(),
            dao.paydays(),
            dao.budgets(),
            dao.goals(),
            dao.goalMoves(),
            dao.goalPaydays(),
            dao.billMoney(),
        )
    }

    fun settings(): Settings = row().let {
        Settings(
            paySchedule = PayScheduleText.read(it.paySchedule),
            cushion = it.cushion,
            recordsSince = it.recordsSince?.let(LocalDate::ofEpochDay),
            setupFinished = it.setupFinished,
            scheduleSince = it.scheduleSince?.let(LocalDate::ofEpochDay),
            jokesMuted = it.jokesMuted,
            coinsAskedOn = it.coinsAskedOn?.let(LocalDate::ofEpochDay),
            gapAnsweredOn = it.gapAnsweredOn?.let(LocalDate::ofEpochDay),
            lastBackupOn = it.lastBackupOn?.let(LocalDate::ofEpochDay),
            appLock = it.appLock,
            hideAmounts = it.hideAmounts,
            names = listOfNotNull(
                it.feesName?.let { name -> OwnName.FEES to name },
                it.interestName?.let { name -> OwnName.INTEREST to name },
                it.untrackedName?.let { name -> OwnName.UNTRACKED to name },
            ).toMap(),
            setupStep = it.setupStep,
            usualPay = it.usualPay,
            payAccountId = it.payAccountId,
            mascot = MascotMemory(
                size = it.mascotSize ?: MascotSize.NORMAL,
                sizedOn = it.mascotSizedOn?.let(LocalDate::ofEpochDay),
                shortSince = it.shortSince?.let(LocalDate::ofEpochDay),
            ),
        )
    }

    internal fun row() = dao.settings() ?: SettingsRow()

    internal fun savedAccounts() = dao.accounts().associate { it.id to Account(it.id, it.kind) }

    internal fun load(): Ledger {
        val accounts = savedAccounts()
        return Ledger.load(dao.transactions().map { it.toTransaction(accounts) }, row().lastTransactionId)
    }

    // One database transaction, so no entry can name an account that is missing from the list.
    internal fun readBook(): Book = database.runInTransaction<Book> {
        val accounts = dao.accounts()
        val byId = accounts.associate { it.id to Account(it.id, it.kind) }
        val entries = dao.transactions().map { it.toEntry(byId) }
        val ledger = Ledger.load(entries.map { it.transaction }, row().lastTransactionId)
        Book(accounts, entries, ledger, settings(), plans())
    }

    // An event naming an account that is not saved, or with the wrong kind, would stop everything loading.
    private fun savableRow(transaction: Transaction, note: String, budgetId: Long?, paidWith: Long? = null): TransactionRow {
        val row = transaction.toRow(note.trim().ifEmpty { null }, budgetId).copy(paidWith = paidWith)
        require(row.toTransaction(savedAccounts()) == transaction) { "That account is not saved" }
        return row
    }

    private fun TransactionRow.toEntry(accounts: Map<Long, Account>) =
        Entry(toTransaction(accounts), note.orEmpty(), budgetId)

    private fun requireNotLater(date: LocalDate, today: LocalDate) =
        require(date <= today) { "The date cannot be in the future" }
}
