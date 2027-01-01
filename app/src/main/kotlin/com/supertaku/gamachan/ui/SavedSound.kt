package com.supertaku.gamachan.ui

import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.GoalChange
import com.supertaku.gamachan.data.GoalMoved
import com.supertaku.gamachan.data.PaidAlready
import com.supertaku.gamachan.data.Tied
import com.supertaku.gamachan.data.Undoable
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.mascot.Reaction
import com.supertaku.gamachan.mascot.reaction
import java.time.LocalDate

/** How a save is heard, by what it did to this book, which already holds it. Mostly it is the coin. */
fun Book.savedSound(changes: List<Undoable>, today: LocalDate): Sound {
    if (reaction(changes, today) is Reaction.GoalReached) return Sound.GOAL
    val added = changes.filterIsInstance<Change>().filter { it.isNew }.map { it.id }.toSet()
    val events = entries.filter { it.transaction.id in added }.map { it.transaction.event }
    val loans = events.mapNotNull {
        when (it) {
            is Event.Repay -> it.lender
            is Event.Collect -> it.borrower
            else -> null
        }
    }
    val tied = added + changes.filterIsInstance<Tied>().map { it.entryId }
    return when {
        loans.any { ledger.balance(it) == 0L } -> Sound.LOAN
        events.any { it is Event.CardPayment } || changes.any { it is PaidAlready } || plans.settled.any { it.transactionId in tied } -> Sound.BILL
        events.any { it is Event.Collect } || changes.any { it is GoalChange || it is GoalMoved } -> Sound.MONEY
        else -> Sound.SAVED
    }
}
