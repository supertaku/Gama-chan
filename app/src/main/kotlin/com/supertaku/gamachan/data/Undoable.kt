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
