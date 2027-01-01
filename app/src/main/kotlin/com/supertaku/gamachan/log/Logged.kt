package com.supertaku.gamachan.log

import android.content.res.Resources
import com.supertaku.gamachan.R
import com.supertaku.gamachan.budgets.NONE
import com.supertaku.gamachan.budgets.budgets
import com.supertaku.gamachan.budgets.isNone
import com.supertaku.gamachan.budgets.of
import com.supertaku.gamachan.count.overspent
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.correctionAfter
import com.supertaku.gamachan.entry.keptUsed
import com.supertaku.gamachan.entry.shortage
import com.supertaku.gamachan.entry.toDraft
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.plan.offers
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.capitalized
import com.supertaku.gamachan.ui.formatPesos
import java.time.LocalDate
import kotlin.math.abs

// A line that is clear is saved as it is sent. What was understood is said afterwards, beside Undo.

/**
 * Whether nothing about this entry has to be asked. A line that may be paying a bill is asked about, or the bill
 * would be counted twice. [quiet] is over a locked phone, where the app asks about bills once it is unlocked.
 */
fun LogCard.isClear(book: Book, today: LocalDate, quiet: Boolean = false): Boolean {
    if (photo != null || typeSuggested || missing(book.accounts, book.plans.budgets).isNotEmpty()) return false
    if ((parseCentavos(draft.amount) ?: 0L) <= 0L) return false
    // Someone new may be a word that was misread.
    if (draft.type.isLoan && draft.personRow(book.accounts) == null) return false
    return quiet || withGoals(book, today).goals == null && book.offers(draft, today).isEmpty() && book.correctionAfter(draft) == null
}

/**
 * The same for all of them together, which may take more out of an account than there is. When it is more than is safe
 * to spend, what is really there is asked right away.
 */
fun List<LogCard>.areClear(book: Book, today: LocalDate, quiet: Boolean = false): Boolean {
    if (!all { it.isClear(book, today, quiet) }) return false
    val drafts = map { it.draft }
    return book.overspent(this, today) != null || book.shortage(drafts) == null && book.keptUsed(drafts) == null
}

/** What was saved of one line, to be said back. */
data class Logged(
    val type: EntryType,
    val amount: Long,
    /** What it was, or the category when that was not said. */
    val item: String,
    val account: String,
    /** Where a transfer went. */
    val to: String?,
    /** What it counts in, when money was spent or came back. */
    val counted: Counted?,
    val added: Added? = null,
) {
    /** [budget] is null when it is in none, and that has no limit. */
    data class Counted(val budget: String?, val left: Long)

    /** The goal it was added to, with what that has now. */
    data class Added(val goal: String, val saved: Long)
}

/** The one entry that was just saved, as it is in the records now. */
fun Book.logged(changes: List<Change>, today: LocalDate): Logged? {
    val id = changes.filter { it.isNew }.singleOrNull()?.id ?: return null
    val entry = entries.find { it.transaction.id == id } ?: return null
    val draft = entry.toDraft() ?: return null
    fun name(id: Long?) = accounts.find { it.id == id }?.name.orEmpty()
    val spends = draft.type == EntryType.EXPENSE || draft.type == EntryType.REFUND
    val budget = draft.categoryId?.let { plans.budgets.of(it, entry.budgetId, entry.transaction.date) }
    val rows = budgets(today).rows
    val state = if (budget == null) rows.find { it.budget.isNone && spends } else rows.find { it.budget.id == budget.id }
    val goal = plans.goalMoves.singleOrNull { it.transactionId == id && draft.type == EntryType.INCOME }
        ?.let { move -> goals().find { it.goal.id == move.goalId } }
    return Logged(
        type = draft.type,
        amount = parseCentavos(draft.amount) ?: return null,
        item = draft.note.capitalized().ifBlank { name(draft.categoryId) }.ifBlank { draft.personName(accounts) },
        account = name(draft.accountId),
        to = draft.toId?.let(::name)?.takeIf { draft.type == EntryType.TRANSFER },
        counted = if (spends) Logged.Counted(state?.name, state?.left ?: 0) else null,
        added = goal?.let { Logged.Added(it.goal.name, it.saved) },
    )
}

/** Money that came into the account. */
private val INTO = setOf(EntryType.INCOME, EntryType.REFUND, EntryType.BORROW, EntryType.COLLECT)

/** "Saved ₱200, Jollibee, from Cash. Food has ₱2,600 left." [quiet] leaves out what the records say. */
fun Logged.said(resources: Resources, quiet: Boolean = false): String {
    val pesos = formatPesos(amount)
    val first = when {
        to != null -> resources.getString(R.string.saved_moved, pesos, account, to)
        else -> resources.getString(if (type in INTO) R.string.saved_into else R.string.saved_from, pesos, item, account)
    }
    if (added != null) {
        val then = if (quiet) {
            resources.getString(R.string.saved_added, added.goal)
        } else {
            resources.getString(R.string.saved_goal, added.goal, formatPesos(added.saved))
        }
        return "$first $then"
    }
    val budget = counted?.budget
    val then = when {
        counted == null -> return first
        budget == null || quiet && budget == NONE -> resources.getString(R.string.saved_no_budget)
        budget == NONE -> resources.getString(
            if (counted.left < 0) R.string.saved_none_over else R.string.saved_none_left,
            formatPesos(abs(counted.left)),
        )
        quiet -> resources.getString(R.string.saved_counted, budget)
        counted.left < 0 -> resources.getString(R.string.saved_over, budget, formatPesos(abs(counted.left)))
        else -> resources.getString(R.string.saved_left, budget, formatPesos(counted.left))
    }
    return "$first $then"
}
