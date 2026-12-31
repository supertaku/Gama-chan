package com.supertaku.gamachan.count

import com.supertaku.gamachan.Form
import com.supertaku.gamachan.budgets.safeNow
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.Undoable
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.countedAlready
import com.supertaku.gamachan.log.LogCard
import com.supertaku.gamachan.log.save
import com.supertaku.gamachan.plan.Confirms
import com.supertaku.gamachan.setup.parseCentavos
import java.time.LocalDate

// Spending of more than is safe to spend is saved only together with what is really in the account it came from.
// More was there than the records say, or money kept for something else is used: either way they have to be right.

/** New spending that comes to more than is safe to spend. */
data class Overspent(
    val spent: Long,
    /** What was safe to spend before it. */
    val safe: Long,
    /** What it comes out of. */
    val accounts: List<AccountRow>,
)

/** Thrown to take back a save that has to wait for the balances of [overspent]. */
class BalanceFirst(val overspent: Overspent) : IllegalArgumentException("Type what is really in the account first.")

/**
 * What these [cards] spend beyond what is safe to spend, or null when it is enough. Bills, installments and goals are
 * taken off safe to spend already, and so is what a correction has counted. Money in an account that is not for
 * spending was never in it.
 */
fun Book.overspent(cards: List<LogCard>, today: LocalDate): Overspent? {
    val spending = cards.mapNotNull { card ->
        val account = spendsSafe(card) ?: return@mapNotNull null
        account to (parseCentavos(card.draft.amount)?.takeIf { it > 0 } ?: return@mapNotNull null)
    }
    if (spending.isEmpty()) return null
    val spent = spending.sumOf { it.second }
    // With no payday to count up to, nothing says what is safe.
    val safe = safeNow(today) ?: return null
    return if (spent > safe) Overspent(spent, safe, spending.map { it.first }.distinct()) else null
}

private fun Book.spendsSafe(card: LogCard): AccountRow? {
    val draft = card.draft
    if (draft.id != null || draft.type != EntryType.EXPENSE || draft.installment || card.confirms is Confirms.Bill) return null
    if (draft.countedAlready(this) != null) return null
    return accounts.find { it.id == draft.accountId }?.takeIf { it.kind.isCard || it.kind.isMoney && it.forSpending }
}

/** What was typed in this form, a card to an entry. */
val Form.typedCards: List<LogCard>
    get() = when (this) {
        is Form.Entry -> listOf(LogCard(draft, confirms = confirms))
        is Form.Confirm -> cards
        else -> emptyList()
    }

private fun Form.saveEntries(store: Store, today: LocalDate): List<Change> = when (this) {
    // A bill picked for it is marked paid with it, as on the card that checks a typed one.
    is Form.Entry -> if (confirms == null) draft.save(store, today) else typedCards.save(store, today)
    else -> typedCards.save(store, today)
}

/** Saves what was typed. Throws [BalanceFirst], having saved nothing, when it is more than is safe to spend. */
fun Form.saveChecked(store: Store, today: LocalDate = LocalDate.now()): List<Change> = store.together {
    val overspent = store.snapshot().overspent(typedCards, today)
    // Saved first, so that anything else that is wrong with it is said on its own form.
    val changes = saveEntries(store, today)
    if (overspent != null) throw BalanceFirst(overspent)
    changes
}

/** The step that asks for the balances, over the form it was typed in. The boxes start empty. */
fun Form.askBalance(overspent: Overspent) =
    Form.Overspending(this, overspent.spent, overspent.safe, overspent.accounts.map { CashCount(it.id) })

/** Saves the spending and what is really in its accounts, all or nothing. Each account ends at what was typed. */
fun Form.Overspending.save(store: Store, today: LocalDate = LocalDate.now()): List<Undoable> = store.together {
    under.saveEntries(store, today) + CountDraft(counts).save(store, today)
}

/** What each account would have by the records once these [cards] are saved. For a card, what is owed on it. */
fun Book.recordedAfter(account: AccountRow, cards: List<LogCard>): Long {
    val spent = cards.filter { it.draft.accountId == account.id && spendsSafe(it) != null }
        .sumOf { parseCentavos(it.draft.amount) ?: 0L }
    val left = balance(account) - spent
    return if (account.kind.isCard) -left else left
}
