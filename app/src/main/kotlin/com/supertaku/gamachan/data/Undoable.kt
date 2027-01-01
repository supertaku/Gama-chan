package com.supertaku.gamachan.data

// What a save did, so that Undo can take it back.

/** One thing a save did, so that Undo can take it back. */
sealed interface Undoable

/**
 * What one save did to an entry. [before] is null for a new one, and [removed] is true if the save took the
 * entry away. Goal money saved with a new entry goes with it.
 */
data class Change(val id: Long, val before: Entry? = null, val removed: Boolean = false) : Undoable {
    val isNew: Boolean get() = before == null && !removed
}

/**
 * An entry the owner deleted, with all that was tied to it: the bill or payday it paid, and the money set aside
 * with it.
 */
data class EntryRemoval(
    val entry: Entry,
    val settled: List<SettledRow>,
    val paydays: List<PaydayRow>,
    val goalMoves: List<GoalMoveRow>,
    val goalPaydays: List<GoalPaydayRow>,
    val billMoney: List<BillMoneyRow>,
    /** The transfers that were saved with it, when it was pay. */
    val parts: List<EntryRemoval> = emptyList(),
    /** The pay it was saved with, when it was such a transfer itself. */
    val paidWith: Long? = null,
) : Undoable

/** A budget that was set, changed or removed. [before] is what it was, or null if there was none. */
data class BudgetChange(val id: Long, val before: BudgetRow?) : Undoable

/** Goal money set aside or taken back, with no entry of its own. */
data class GoalChange(val moveId: Long) : Undoable

/** Money of one goal that is now for another, in the same account. */
data class GoalMoved(val outId: Long, val intoId: Long) : Undoable

/** The share of a goal on these paydays was passed over. */
data class GoalSkipped(val goalId: Long, val scheduled: List<Long>) : Undoable

data class GoalRemoval(
    val goal: GoalRow,
    val moves: List<GoalMoveRow>,
    val paydays: List<GoalPaydayRow>,
) : Undoable

/** Money set aside for a bill, with no entry of its own. */
data class BillMoneyChange(val id: Long) : Undoable

/** What the bill says was typed in place of an estimate. [due] and [amount] are what was there before. */
data class BillAmountChange(val plannedId: Long, val due: Long?, val amount: Long?) : Undoable

/** Money of a bill that is no longer set aside. */
data class BillMoneyTaken(val rows: List<BillMoneyRow>) : Undoable

/** One due date of a bill was passed over. */
data class PlannedSkipped(val plannedId: Long, val due: Long) : Undoable

/** One due date of a bill was marked as already paid. */
data class PaidAlready(val plannedId: Long, val due: Long) : Undoable

/** One due date that was marked as already paid is due again. [row] is as it was before. */
data class DueAgain(val row: SettledRow) : Undoable

/** A bill that was deleted, with the dates of it that were passed over and what was set aside for it. */
data class PlannedRemoval(
    val item: PlannedRow,
    val skips: List<SettledRow>,
    val money: List<BillMoneyRow>,
) : Undoable

/**
 * What counting cash, or typing balances again, noted in the settings: as it was before. [coins] is true for
 * a count of cash.
 */
data class Marked(val coinsAskedOn: Long?, val gapAnsweredOn: Long?, val coins: Boolean) : Undoable

/** An entry that was saved before, tied to the bill or payday it paid. */
data class Tied(val entryId: Long) : Undoable
