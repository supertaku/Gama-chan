package com.supertaku.gamachan.data

import com.supertaku.gamachan.accounts.canDelete
import com.supertaku.gamachan.accounts.leftIn
import com.supertaku.gamachan.accounts.startOf
import com.supertaku.gamachan.cards.openingOf
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Ledger
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.goals.goalDues
import com.supertaku.gamachan.goals.lowestHeld
import com.supertaku.gamachan.mascot.MascotMemory
import com.supertaku.gamachan.mascot.MascotSize
import com.supertaku.gamachan.mascot.remembered
import com.supertaku.gamachan.plan.FAR_DAYS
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
    /** The day the pay schedule was last changed, or null if it never was. */
    val scheduleSince: LocalDate? = null,
    /** Gama-chan makes no jokes. */
    val jokesMuted: Boolean = false,
    val mascot: MascotMemory = MascotMemory(),
    /** The day cash was last counted or the offer turned down. Null before the first. */
    val coinsAskedOn: LocalDate? = null,
    /** The day balances were last typed again after days away, or that offer skipped. */
    val gapAnsweredOn: LocalDate? = null,
    /** The day of the last good backup. Null before the first. */
    val lastBackupOn: LocalDate? = null,
    /** The app asks for a fingerprint or the phone's screen lock before it shows anything. */
    val appLock: Boolean = false,
    /** Every amount of the records is covered up. */
    val hideAmounts: Boolean = false,
    /** The owner's own names for what the app adds by itself. One not in here has its usual name. */
    val names: Map<OwnName, String> = emptyMap(),
    /** The step of setting up the owner stopped at, or null when there is nothing left to finish. */
    val setupStep: Int? = null,
) {
    /**
     * Paydays are asked about only after this day. Those before it are in the opening balances, or belong to
     * a schedule that is no longer used. Null until setup is finished.
     */
    val paydaysSince: LocalDate?
        get() = recordsSince?.let { first -> scheduleSince?.takeIf { it > first } ?: first }
}

/** The settings needed before any screen is drawn. */
data class Gate(
    val setupFinished: Boolean,
    val lastBackupOn: LocalDate?,
    val appLock: Boolean,
    val hideAmounts: Boolean,
)

/** An account to make in setup. [balance] is what is in it, or what is owed on a card. */
data class NewAccount(val name: String, val kind: AccountKind, val balance: Long, val forSpending: Boolean)

/** One thing a save did, so that Undo can take it back. */
sealed interface Undoable

/**
 * What one save did to an entry. [before] is null for a new one, and [removed] is true if the save took the
 * entry away. Goal money saved with a new entry goes with it.
 */
data class Change(val id: Long, val before: Entry? = null, val removed: Boolean = false) : Undoable {
    val isNew: Boolean get() = before == null && !removed
}

/** A budget that was set, changed or removed. [before] is what it was, or null if there was none. */
data class BudgetChange(val categoryId: Long, val before: BudgetRow?) : Undoable

/** Goal money set aside or taken back, with no entry of its own. */
data class GoalChange(val moveId: Long) : Undoable

/**
 * What counting cash, or typing balances again, noted in the settings: as it was before. [coins] is true for
 * a count of cash.
 */
data class Marked(val coinsAskedOn: Long?, val gapAnsweredOn: Long?, val coins: Boolean) : Undoable

/** An entry that was saved before, tied to the bill or payday it paid. */
data class Tied(val entryId: Long) : Undoable

/** What would have to go elsewhere if a category were deleted. */
data class CategoryUse(val entries: Int, val bills: Int, val budget: Boolean) {
    val used: Boolean get() = entries > 0 || bills > 0 || budget
}

/** Where the records of a deleted category go: into Random, or into another one. */
sealed interface MoveTo {
    data object Random : MoveTo

    data class Other(val categoryId: Long) : MoveTo
}

/** What Random is called when it is made. The one for income has a name of its own, as every category does. */
private const val RANDOM = "Random"
private const val RANDOM_INCOME = "Random income"

private val AccountKind.isCategory: Boolean get() = this == AccountKind.EXPENSE || this == AccountKind.INCOME

val AccountRow.isCategory: Boolean get() = kind.isCategory

/** Whether this is where records without another place go. The owner may have renamed it. */
val AccountRow.isRandom: Boolean get() = kind.isCategory && isStarter(RANDOM)

private data class Category(val name: String, val kind: AccountKind, val neverFlexible: Boolean = false)

private const val FAMILY = "Family"

/** A bill with more payments than this is one without an end. */
private const val MOST_PAYMENTS = 999

private val STARTING_CATEGORIES = listOf(
    Category("Food", AccountKind.EXPENSE),
    Category("Transport", AccountKind.EXPENSE),
    Category("Bills", AccountKind.EXPENSE, neverFlexible = true),
    Category("Home", AccountKind.EXPENSE),
    Category(FAMILY, AccountKind.EXPENSE, neverFlexible = true),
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
            "goal_moves", "goal_paydays",
        )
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
     * or none. Budgets and goal money go back to what they were.
     * Throws [IllegalArgumentException] with a message if any part is refused.
     */
    fun takeBack(changes: List<Undoable>, today: LocalDate = LocalDate.now()) = together {
        val (corrections, others) = changes.partition { it.lowersCorrection() }
        // The last one saved first, as it may depend on those before it.
        (corrections + others).asReversed().forEach { change ->
            when (change) {
                is Change -> takeBack(change, today)
                is BudgetChange -> putBudget(change.categoryId, change.before)
                is GoalChange -> {
                    dao.deleteGoalMove(change.moveId)
                    dao.deletePaydaysOfMove(change.moveId)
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
            dao.insert(savableRow(before.transaction, before.note))
        } else {
            edit(change.id, before.transaction.date, before.transaction.event, before.note, today)
        }
    }

    /** Returns the new account as the engine knows it. There is no way to change its kind later. */
    fun addAccount(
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
    fun renamePerson(id: Long, name: String) {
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

    /** Adds a category of the owner's own. [fixed] keeps it out of usual spending, like bills. */
    fun addCategory(kind: AccountKind, name: String, fixed: Boolean): Account = database.runInTransaction<Account> {
        requireCategoryKind(kind)
        requireFreeCategoryName(name, except = null)
        addAccount(kind, name.trim(), neverFlexible = fixed && kind == AccountKind.EXPENSE)
    }

    /** Renames a category or changes whether it is [fixed]. Its entries stay with it. */
    fun changeCategory(id: Long, name: String, fixed: Boolean) {
        database.runInTransaction {
            val old = category(id)
            requireFreeCategoryName(name, except = id)
            dao.update(old.copy(name = name.trim(), neverFlexible = fixed && old.kind == AccountKind.EXPENSE))
        }
    }

    /** Stops offering a category for new entries, or offers it again. Nothing recorded with it changes. */
    fun hideCategory(id: Long, hidden: Boolean) {
        database.runInTransaction {
            val old = category(id)
            // Without one left, a new entry could never be given a category.
            require(!hidden || dao.accounts().any { it.kind == old.kind && !it.hidden && it.id != id }) {
                "Keep at least one category showing."
            }
            dao.update(old.copy(hidden = hidden))
        }
    }

    /** What is recorded or planned with a category. */
    fun categoryUse(id: Long): CategoryUse = database.runInTransaction<CategoryUse> {
        CategoryUse(
            entries = dao.transactions().count { it.otherId == id || it.extraCategoryId == id },
            bills = dao.planned().count { it.categoryId == id },
            budget = budget(id) != null,
        )
    }

    /**
     * Deletes a category. Its entries and bills go [to] another one of its kind and from then on show only that
     * one, so this cannot be undone. Its budget is removed. With no entry or bill, [to] may be null.
     */
    fun deleteCategory(id: Long, to: MoveTo?) {
        database.runInTransaction {
            val old = category(id)
            val use = categoryUse(id)
            if (use.entries > 0 || use.bills > 0) {
                val target = when (val next = requireNotNull(to) { "Choose where its entries go." }) {
                    MoveTo.Random -> randomCategory(old.kind)
                    is MoveTo.Other -> category(next.categoryId)
                }
                require(target.id != id && target.kind == old.kind) { "Choose another category of the same kind." }
                dao.moveCategory(id, target.id)
                dao.moveExtraCategory(id, target.id)
                dao.movePlannedCategory(id, target.id)
                standIn(old, target)
            }
            require(dao.accounts().any { it.kind == old.kind && !it.hidden && it.id != id }) {
                "Keep at least one category showing."
            }
            dao.deleteBudget(id)
            dao.deleteAccount(id)
            // Everything has to load as before, or nothing is deleted.
            load()
        }
    }

    // The one made for records without another place, or the owner's own of that name. Made when first needed.
    private fun randomCategory(kind: AccountKind): AccountRow {
        val rows = dao.accounts()
        rows.find { it.kind == kind && it.isStarter(RANDOM) }?.let { random ->
            if (random.hidden) dao.update(random.copy(hidden = false))
            return random.copy(hidden = false)
        }
        val usual = if (kind == AccountKind.INCOME) RANDOM_INCOME else RANDOM
        val name = generateSequence(1) { it + 1 }
            .map { if (it == 1) usual else "$usual $it" }
            .first { name -> rows.none { it.kind.isCategory && it.isNamed(name) } }
        return category(addAccount(kind, name, starter = RANDOM).id)
    }

    // Where the app looked for the deleted one, such as Salary, it finds the one its records went to. Not for
    // family: that would call everything else in there family support too.
    private fun standIn(old: AccountRow, target: AccountRow) {
        val roles = old.starter?.split('|').orEmpty().filter { it != FAMILY && it != RANDOM }
        if (roles.isEmpty()) return
        dao.update(target.copy(starter = ((target.starter ?: target.name).split('|') + roles).distinct().joinToString("|")))
    }

    /** Gives what the app adds by itself another name. An empty one brings the usual name back. */
    fun rename(own: OwnName, name: String) {
        database.runInTransaction {
            val wanted = name.trim().ifEmpty { null }
            if (wanted != null) {
                requireFreeCategoryName(wanted, except = null)
                require(settings().names.none { (other, said) -> other != own && said.equals(wanted, ignoreCase = true) }) {
                    "Another category has that name."
                }
            }
            val row = row()
            dao.save(
                when (own) {
                    OwnName.FEES -> row.copy(feesName = wanted)
                    OwnName.INTEREST -> row.copy(interestName = wanted)
                    OwnName.UNTRACKED -> row.copy(untrackedName = wanted)
                },
            )
        }
    }

    /** Sets the budget of a category, or changes it: for each month, or with [eachPayday] for each payday. */
    fun setBudget(categoryId: Long, amount: Long, eachPayday: Boolean = false): BudgetChange =
        database.runInTransaction<BudgetChange> {
            require(category(categoryId).kind == AccountKind.EXPENSE) { "Only spending has a budget." }
            demand(amount > 0, Spot.AMOUNT) { "Type an amount more than zero." }
            val schedule = settings().paySchedule
            require(!eachPayday || schedule !is PaySchedule.Irregular || schedule.dates.isNotEmpty()) {
                "Add a pay date first, in Plan, Upcoming."
            }
            val before = budget(categoryId)
            putBudget(categoryId, BudgetRow(categoryId, amount, eachPayday))
            BudgetChange(categoryId, before)
        }

    /** The category and its entries stay. */
    fun removeBudget(categoryId: Long): BudgetChange = database.runInTransaction<BudgetChange> {
        val before = budget(categoryId)
        putBudget(categoryId, null)
        BudgetChange(categoryId, before)
    }

    /**
     * Adds a goal, or changes the one with the same id. A plan it did not have before counts from the next
     * payday whose pay is not in yet. Returns the goal's id.
     */
    fun saveGoal(goal: GoalRow, today: LocalDate = LocalDate.now()): Long = database.runInTransaction<Long> {
        val row = goal.copy(name = goal.name.trim())
        demand(row.name.isNotEmpty(), Spot.NAME) { "Give it a name." }
        require(row.target >= 0) { "The amount cannot be below zero." }
        require(row.perPayday == null || row.wantedBy == null) { "Plan an amount or a date, not both." }
        demand(row.perPayday == null || row.perPayday > 0, Spot.EACH_PAYDAY) { "Plan an amount more than zero." }
        demand(row.wantedBy == null || row.target > 0, Spot.TARGET) { "Type how much you need, or leave the date out." }
        val saved = if (row.id == 0L) null else savedGoal(row.id)
        require(row.wantedBy == null || row.wantedBy == saved?.wantedBy || row.wantedBy > today.toEpochDay()) {
            "Pick a date that is still to come."
        }
        val old = saved ?: return@runInTransaction dao.insert(row.copy(since = planStart(today), finishedOn = null))
        val planned = old.perPayday != null || old.wantedBy != null
        dao.update(row.copy(since = if (planned) old.since else planStart(today), finishedOn = old.finishedOn))
        row.id
    }

    // The first payday a new plan counts, as days since 1970-01-01: not one whose pay was confirmed before it.
    private fun planStart(today: LocalDate): Long {
        val paid = dao.paydays().filter { it.transactionId != null }.maxOfOrNull { it.scheduled }
        return maxOf(today.toEpochDay(), paid?.plus(1) ?: 0L)
    }

    /**
     * Marks a goal finished on [on], or with null opens it again. What was set aside stays on record, but a
     * finished goal holds nothing back.
     */
    fun finishGoal(id: Long, on: LocalDate?, today: LocalDate = LocalDate.now()) {
        database.runInTransaction {
            val goal = savedGoal(id)
            // The paydays that passed while it was finished were not missed.
            val since = if (on == null && goal.finishedOn != null) planStart(today) else goal.since
            dao.update(goal.copy(finishedOn = on?.toEpochDay(), since = since))
        }
    }

    /** Forgets a goal and what was set aside for it. Every entry stays, transfers too. */
    fun deleteGoal(id: Long) {
        database.runInTransaction {
            dao.deleteGoal(id)
            dao.deleteMovesOfGoal(id)
            dao.deletePaydaysOfGoal(id)
        }
    }

    /**
     * Sets money in an account aside for a goal. It moves no money. Whatever the amount, it is this goal's share
     * of the paydays that have come: the rest is spread over those ahead.
     */
    fun setAside(goalId: Long, accountId: Long, amount: Long, today: LocalDate = LocalDate.now()): GoalChange =
        database.runInTransaction<GoalChange> {
            val come = paydaysCome(goalId, today)
            val move = GoalMoveRow(goalId = goalId, date = today.toEpochDay(), amount = amount, toId = accountId)
            val change = saveGoalMove(move)
            come.forEach { dao.save(GoalPaydayRow(goalId, it, moveId = change.moveId)) }
            change
        }

    /** Passes over a goal's share of the paydays that have come. */
    fun skipGoal(goalId: Long, today: LocalDate = LocalDate.now()) {
        database.runInTransaction { paydaysCome(goalId, today).forEach { dao.save(GoalPaydayRow(goalId, it)) } }
    }

    // The paydays that have come whose share of a goal is still waiting, by the schedule's own dates.
    private fun paydaysCome(goalId: Long, today: LocalDate): List<Long> = readBook()
        .goalDues(today, today.plusDays(FAR_DAYS))
        .filter { it.goal.goal.id == goalId && (it.ready || it.date <= today) }
        .flatMap { due -> due.covers.map { it.toEpochDay() } }

    /** Frees money that was set aside in an account. It moves no money. */
    fun takeFromGoal(goalId: Long, accountId: Long, amount: Long, today: LocalDate = LocalDate.now()): GoalChange =
        saveGoalMove(GoalMoveRow(goalId = goalId, date = today.toEpochDay(), amount = amount, fromId = accountId))

    /**
     * Ties a transfer just saved to a goal, so that the goal's money moves with it and is not taken off safe to
     * spend a second time. Moves no more than the goal has where the money came from.
     */
    fun tieToGoal(transactionId: Long, goalId: Long) {
        database.runInTransaction {
            val transaction = entry(transactionId).transaction
            val event = transaction.event
            require(event is Event.Transfer) { "Only a transfer can move a goal's money." }
            val held = held(goalId, event.from.id, except = null)
            require(held > 0) { "Nothing is set aside there for that goal." }
            saveGoalMove(
                GoalMoveRow(
                    goalId = goalId,
                    date = transaction.date.toEpochDay(),
                    amount = minOf(event.amount, held),
                    fromId = event.from.id,
                    toId = event.to.id,
                    transactionId = transactionId,
                ),
            )
        }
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

    /**
     * Deletes an account nothing was recorded or planned with. What it started with goes too.
     */
    fun deleteAccount(id: Long) {
        database.runInTransaction {
            val row = ownAccount(id)
            val book = readBook()
            require(book.canDelete(row)) { "This account has entries. Close it instead." }
            requireAnotherOpen(row)
            book.startOf(id)?.let { delete(it.transaction.id) }
            dao.deleteAccount(id)
        }
    }

    /**
     * Closes an account: it is no longer offered or listed, and its entries stay and keep its name. The money
     * left in it, its bills and what goals have in it go to the account [toId], which is needed only when there
     * is any of that. A card has to be paid first.
     */
    fun closeAccount(id: Long, toId: Long?, today: LocalDate = LocalDate.now()) {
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
                dao.planned().filter { it.accountId == id }.forEach { dao.update(it.copy(accountId = target.id)) }
            }
            // A payment planned to a card that is closed is for nothing.
            dao.planned().filter { it.cardId == id }.forEach { deletePlanned(it.id) }
            dao.update(row.copy(hidden = true))
        }
    }

    /** Opens a closed account again, as it was left. */
    fun reopenAccount(id: Long) {
        database.runInTransaction { dao.update(ownAccount(id).copy(hidden = false)) }
    }

    private fun ownAccount(id: Long): AccountRow {
        val row = requireNotNull(dao.accounts().find { it.id == id }) { "That account is not saved" }
        requireOwnKind(row.kind)
        return row
    }

    // Every entry needs an account with money.
    private fun requireAnotherOpen(row: AccountRow) =
        require(!row.kind.isMoney || dao.accounts().any { it.kind.isMoney && !it.hidden && it.id != row.id }) {
            "Keep at least one account. Add another one first."
        }

    /** Every record and setting, read in one go, for a backup or an export. */
    fun contents(): Contents = database.runInTransaction<Contents> {
        database.openHelper.writableDatabase.readContents()
    }

    /**
     * Replaces every record and setting with [contents], as restoring a backup does, or nothing. What is
     * written is read back the way the app reads it, and any problem with it throws and leaves everything as
     * it was. [backedUpOn] becomes the day of the last backup. A backup can turn the app lock on, never off.
     */
    fun replaceAll(contents: Contents, backedUpOn: LocalDate? = null) {
        database.runInTransaction {
            val locked = dao.settings()?.appLock == true
            database.openHelper.writableDatabase.writeContents(contents)
            check(database.openHelper.writableDatabase.readContents() == contents) { "Not written as it was read" }
            requireSensible(contents)
            if (locked) dao.save(row().copy(appLock = true))
            if (backedUpOn != null) dao.save(row().copy(lastBackupOn = backedUpOn.toEpochDay()))
        }
    }

    fun setAppLock(on: Boolean) {
        database.runInTransaction { dao.save(row().copy(appLock = on)) }
    }

    fun setSetupStep(step: Int?) {
        database.runInTransaction { dao.save(row().copy(setupStep = step)) }
    }

    fun hideAmounts(hidden: Boolean) {
        database.runInTransaction { dao.save(row().copy(hideAmounts = hidden)) }
    }

    /** Notes that a good backup was made [on] this day. Only for a file that is fully written. */
    fun backedUp(on: LocalDate) {
        database.runInTransaction { dao.save(row().copy(lastBackupOn = on.toEpochDay())) }
    }

    // The rules that saving keeps, asked of a whole database that came from a file.
    private fun requireSensible(contents: Contents) {
        require(contents.tables.getValue("settings").size == 1 && dao.settings()?.setupFinished == true) {
            "The settings are not there"
        }
        // Reads every account, entry, plan and setting: a kind, type or date that is unknown fails here.
        val book = readBook()
        book.ledger.requireAllLoansHold()
        book.ledger.netWorth()
        requireGoalsHold()
        val accounts = savedAccounts()
        book.plans.planned.forEach {
            require(it.repeats in REPEAT_CODES) { "A plan repeats in an unknown way" }
            require(it.payments == null || it.payments > 0) { "A plan without a payment" }
            it.event(accounts)
        }
        val goals = book.plans.goals.map { it.id }.toSet()
        book.plans.goalMoves.forEach { move ->
            require(move.goalId in goals && move.amount > 0) { "Goal money without a goal" }
            val places = listOfNotNull(move.fromId, move.toId)
            require(places.isNotEmpty() && places.all { accounts[it]?.kind?.isMoney == true }) {
                "Goal money in no account"
            }
        }
        require(book.plans.goals.all { it.perPayday == null || it.wantedBy == null }) { "A goal with two plans" }
        require(book.plans.goalPaydays.all { it.goalId in goals }) { "A payday without a goal" }
        book.plans.budgets.forEach {
            require(accounts[it.categoryId]?.kind == AccountKind.EXPENSE) { "A budget without a category" }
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
            dao.goalMoves().filter { it.transactionId == id }.forEach { dao.update(followed(it, transaction)) }
            requireGoalsHold()
            transaction
        }

    /**
     * Also forgets whatever this entry confirmed, so that bill or payday is waiting again, and the goal money
     * saved with it.
     */
    fun delete(id: Long) {
        database.runInTransaction {
            load().delete(id)
            dao.deleteTransaction(id)
            dao.unsettle(id)
            dao.unconfirm(id)
            dao.deleteMovesOfEntry(id)
            dao.deletePaydaysOfEntry(id)
            requireGoalsHold()
        }
    }

    /**
     * Gives back to each balance correction, by id, what it had counted that is now recorded as an entry: the
     * amounts for one are added up, and a correction that comes to nothing is removed.
     */
    fun lowerCorrections(counted: List<Pair<Long, Long>>, today: LocalDate = LocalDate.now()): List<Change> =
        database.runInTransaction<List<Change>> {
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
        Plans(
            dao.planned(),
            dao.settled(),
            dao.paydays(),
            dao.budgets(),
            dao.goals(),
            dao.goalMoves(),
            dao.goalPaydays(),
        )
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

    /** Marks the payment due on [due] as made by an entry that is saved already. */
    fun settleWith(entryId: Long, plannedId: Long, due: LocalDate): Tied = database.runInTransaction<Tied> {
        val item = requireNotNull(dao.plannedItem(plannedId)) { "That bill is not saved" }
        require(!isSettled(plannedId, due)) { "That one is already paid." }
        requirePays(item, entry(entryId).transaction.event)
        dao.save(SettledRow(plannedId, due.toEpochDay(), entryId))
        Tied(entryId)
    }

    /** The same for the payday on [scheduled] and money received that is saved already. */
    fun confirmPaydayWith(entryId: Long, scheduled: LocalDate): Tied = database.runInTransaction<Tied> {
        require(entry(entryId).transaction.event is Event.Income) { "A payday is confirmed with money received" }
        val old = dao.payday(scheduled.toEpochDay())
        val confirmedBy = old?.transactionId
        require(confirmedBy == null || dao.transaction(confirmedBy) == null) { "That payday is already confirmed." }
        dao.save((old ?: PaydayRow(scheduled.toEpochDay())).copy(transactionId = entryId))
        Tied(entryId)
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
     * Records pay: saves the income, links it to the payday on [scheduled] if it is one, and sets aside the
     * amount in [goals], by goal id, in the account the pay went into. All of it or nothing. A goal with zero is
     * passed over this one time. Removing the entry takes all of it back. Returns null, saving nothing, if that
     * payday was already confirmed.
     */
    fun confirmPayday(
        scheduled: LocalDate?,
        date: LocalDate,
        event: Event,
        note: String,
        today: LocalDate = LocalDate.now(),
        goals: Map<Long, Long> = emptyMap(),
    ): Change? = database.runInTransaction<Change?> {
        require(event is Event.Income) { "A payday is confirmed with money received" }
        require(goals.values.all { it >= 0 }) { "An amount cannot be below zero." }
        val aside = goals.values.sum()
        require(aside <= event.amount) { "The goals come to ${formatPesos(aside - event.amount)} more than the pay." }
        val old = scheduled?.let { dao.payday(it.toEpochDay()) }
        val confirmedBy = old?.transactionId
        if (confirmedBy != null && dao.transaction(confirmedBy) != null) return@runInTransaction null
        val transaction = add(date, event, note, today)
        if (scheduled != null) {
            dao.save((old ?: PaydayRow(scheduled.toEpochDay())).copy(transactionId = transaction.id))
        }
        goals.forEach { (goalId, amount) ->
            val come = paydaysCome(goalId, today)
            if (amount > 0) {
                saveGoalMove(
                    GoalMoveRow(
                        goalId = goalId,
                        date = date.toEpochDay(),
                        amount = amount,
                        toId = event.to.id,
                        transactionId = transaction.id,
                    ),
                )
            }
            come.forEach { dao.save(GoalPaydayRow(goalId, it, transactionId = transaction.id)) }
        }
        Change(transaction.id)
    }

    /** Changes when pay is expected, from [today] on. Irregular pay keeps the dates it already has. */
    fun changeSchedule(schedule: PaySchedule, today: LocalDate = LocalDate.now()) {
        database.runInTransaction {
            val settings = row()
            val old = PayScheduleText.read(settings.paySchedule)
            val same = schedule == old || schedule is PaySchedule.Irregular && old is PaySchedule.Irregular
            if (same) return@runInTransaction
            dao.save(
                settings.copy(paySchedule = PayScheduleText.write(schedule), scheduleSince = today.toEpochDay()),
            )
        }
    }

    /**
     * Makes each account in [real], by id, match what was counted or typed: a balance correction where it
     * differs, and none where it does not. What is owed is typed for a card. [afterGap] is true when balances
     * are typed again after days away, and false for a count of cash. All of it is saved, or none.
     */
    fun count(real: Map<Long, Long>, today: LocalDate = LocalDate.now(), afterGap: Boolean = false): List<Undoable> =
        database.runInTransaction<List<Undoable>> {
            val before = row()
            val accounts = savedAccounts()
            val changes = real.mapNotNull { (id, amount) ->
                val account = requireNotNull(accounts[id]) { "That account is not saved" }
                require(amount >= 0) { "A balance cannot be below zero." }
                val correction = load().correction(account, amount, today) ?: return@mapNotNull null
                Change(add(today, correction, today = today).id)
            }
            val cashCounted = real.keys.any { accounts[it]?.kind == AccountKind.CASH }
            // Read again: each entry added above moved the last id on.
            val row = row()
            dao.save(
                row.copy(
                    coinsAskedOn = if (cashCounted) today.toEpochDay() else row.coinsAskedOn,
                    gapAnsweredOn = if (afterGap) today.toEpochDay() else row.gapAnsweredOn,
                ),
            )
            changes + Marked(before.coinsAskedOn, before.gapAnsweredOn, coins = cashCounted && !afterGap)
        }

    /** Turns down counting cash until another week has passed. */
    fun countAsked(today: LocalDate = LocalDate.now()) {
        database.runInTransaction { dao.save(row().copy(coinsAskedOn = today.toEpochDay())) }
    }

    /** Turns down typing balances again, and with it counting cash for a week. */
    fun skipGap(today: LocalDate = LocalDate.now()) {
        database.runInTransaction {
            dao.save(row().copy(coinsAskedOn = today.toEpochDay(), gapAnsweredOn = today.toEpochDay()))
        }
    }

    /** What to always keep out of safe to spend. Zero for nothing. */
    fun changeCushion(amount: Long) {
        database.runInTransaction {
            require(amount >= 0) { "The cushion cannot be below zero." }
            dao.save(row().copy(cushion = amount))
        }
    }

    /** Whether Gama-chan leaves his jokes out. */
    fun muteJokes(muted: Boolean) {
        database.runInTransaction { dao.save(row().copy(jokesMuted = muted)) }
    }

    /**
     * Has Gama-chan look at the money [today]: he may change size by one step, and notes since when it has been
     * short. Looking again the same day changes nothing unless the money did.
     */
    fun updateMascot(today: LocalDate = LocalDate.now()) {
        database.runInTransaction {
            val book = readBook()
            val next = book.remembered(today)
            if (!book.settings.setupFinished || next == book.settings.mascot) return@runInTransaction
            dao.save(
                row().copy(
                    mascotSize = next.size,
                    mascotSizedOn = next.sizedOn?.toEpochDay(),
                    shortSince = next.shortSince?.toEpochDay(),
                ),
            )
        }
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
            mascot = MascotMemory(
                size = it.mascotSize ?: MascotSize.NORMAL,
                sizedOn = it.mascotSizedOn?.let(LocalDate::ofEpochDay),
                shortSince = it.shortSince?.let(LocalDate::ofEpochDay),
            ),
        )
    }

    /**
     * Saves everything first-run setup asked for, or nothing. Does nothing if setup is already finished,
     * so a second tap cannot add the accounts twice. [step] is the step of the setup that comes next, if any.
     */
    fun finishSetup(accounts: List<NewAccount>, paySchedule: PaySchedule, today: LocalDate, step: Int? = null) {
        database.runInTransaction {
            if (row().setupFinished) return@runInTransaction
            STARTING_CATEGORIES.forEach {
                addAccount(it.kind, it.name, neverFlexible = it.neverFlexible, starter = it.name)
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
                    setupStep = step,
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

    private fun category(id: Long): AccountRow {
        val row = requireNotNull(dao.accounts().find { it.id == id }) { "Choose a category." }
        requireCategoryKind(row.kind)
        return row
    }

    private fun requireCategoryKind(kind: AccountKind) = require(kind.isCategory) { "That is not a category" }

    // One name to a category, whether it is spending or income, or a filter could not tell them apart.
    private fun requireFreeCategoryName(name: String, except: Long?) {
        demand(name.isNotBlank(), Spot.NAME) { "Give the category a name." }
        val other = dao.accounts().find {
            it.kind.isCategory && it.id != except && it.isNamed(name)
        } ?: return
        demand(!other.hidden, Spot.NAME) { "A hidden category has that name. Show that one again, or use another name." }
        throw Refused(Spot.NAME, "Another category has that name.")
    }

    private fun budget(categoryId: Long): BudgetRow? = dao.budgets().find { it.categoryId == categoryId }

    private fun putBudget(categoryId: Long, budget: BudgetRow?) {
        if (budget == null) dao.deleteBudget(categoryId) else dao.save(budget)
    }

    private fun savedGoal(id: Long): GoalRow = requireNotNull(dao.goals().find { it.id == id }) { "Choose a goal." }

    private fun moneyAccount(id: Long): Account {
        val row = requireNotNull(dao.accounts().find { it.id == id }) { "Choose an account." }
        require(row.kind.isMoney) { "Goal money can only be in cash, a bank or an e-wallet." }
        return Account(row.id, row.kind)
    }

    private fun saveGoalMove(move: GoalMoveRow): GoalChange = database.runInTransaction<GoalChange> {
        require(savedGoal(move.goalId).finishedOn == null) { "That goal is finished. Open it again first." }
        demand(move.amount > 0, Spot.AMOUNT) { "Type an amount more than zero." }
        require(move.fromId != move.toId) { "Choose two different accounts." }
        listOfNotNull(move.fromId, move.toId).forEach { moneyAccount(it) }
        if (move.fromId != null) {
            val held = held(move.goalId, move.fromId, except = null)
            require(move.amount <= held) { "Only ${formatPesos(held)} is set aside there for this goal." }
        }
        GoalChange(dao.insert(move))
    }

    // What a goal has in one account, leaving out the move with the id [except].
    private fun held(goalId: Long, accountId: Long, except: Long?): Long = dao.goalMoves()
        .filter { it.goalId == goalId && it.id != except }
        .sumOf { move ->
            (if (move.toId == accountId) move.amount else 0L) - (if (move.fromId == accountId) move.amount else 0L)
        }

    // A move saved with an entry, after that entry was changed. It may not become another kind of entry, or
    // Undo could not put the goal's money back.
    private fun followed(move: GoalMoveRow, transaction: Transaction): GoalMoveRow {
        val event = transaction.event
        val date = transaction.date.toEpochDay()
        if (move.fromId == null) {
            require(event is Event.Income) {
                "Savings from this pay are set aside for a goal, so it has to stay income."
            }
            return move.copy(date = date, toId = event.to.id)
        }
        require(event is Event.Transfer) { "This transfer moved money of a goal, so it has to stay a transfer." }
        val held = maxOf(0L, held(move.goalId, event.from.id, except = move.id))
        return move.copy(
            date = date,
            amount = minOf(event.amount, held),
            fromId = event.from.id,
            toId = event.to.id,
        )
    }

    // No goal may have less than nothing in an account, or safe to spend would come out too high.
    private fun requireGoalsHold() = require(lowestHeld(dao.goalMoves()) >= 0) {
        "Money set aside with this entry was taken back or moved later. Change that in Plan, Goals first."
    }

    // Skipped, or paid by an entry that is still there.
    private fun isSettled(plannedId: Long, due: LocalDate): Boolean {
        val row = dao.settledItem(plannedId, due.toEpochDay()) ?: return false
        val paidBy = row.transactionId ?: return true
        return dao.transaction(paidBy) != null
    }

    // The same rules the engine has for the event that paying it will record.
    private fun requireUsable(item: PlannedRow) {
        demand(item.name.isNotEmpty(), Spot.NAME) { "Give it a name." }
        require(item.repeats in REPEAT_CODES) { "Choose how often it repeats." }
        require(item.payments == null || item.payments in 1..MOST_PAYMENTS) { "Type how many payments there are." }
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
        require(dueDay == null || kind.isCard && dueDay in 1..31) {
            "Only a card or pay later has a due day, from 1 to 31"
        }
    }

    private fun requireOwnKind(kind: AccountKind) =
        require(kind.isMoney || kind.isCard) { "Only cash, bank, e-wallet, a card or pay later" }

    private fun AccountRow.isNamed(name: String): Boolean =
        this.name.trim().equals(name.trim(), ignoreCase = true)

    private fun requireNoAccountNamed(name: String, rows: List<AccountRow>) =
        demand(rows.none { (it.kind.isMoney || it.kind.isCard) && it.isNamed(name) }, Spot.PERSON) {
            "An account already has that name. Give the person another one."
        }

    // The accounts and people that some entry or plan is about.
    private fun usedIds(): Set<Long> = buildSet {
        dao.transactions().forEach {
            add(it.accountId)
            it.otherId?.let { other -> add(other) }
        }
        dao.planned().forEach { it.lenderId?.let { lender -> add(lender) } }
    }

    // Categories have names of their own, so they are left out. So is a person no entry or plan is about.
    private fun requireFreeName(name: String, except: Long?) {
        val used = usedIds()
        val (people, others) = dao.accounts()
            .filter { it.kind.countsInNetWorth && it.id != except }
            .partition { it.kind.isLoan }
        nameProblem(others.map { it.name } + name)?.let { throw Refused(Spot.NAME, it.message) }
        demand(people.none { it.id in used && it.name.trim().equals(name.trim(), ignoreCase = true) }, Spot.NAME) {
            "Someone on your loans has that name. Give the account another one."
        }
    }
}
