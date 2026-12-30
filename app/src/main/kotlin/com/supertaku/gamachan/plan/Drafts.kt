package com.supertaku.gamachan.plan

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.SplitRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.log.guessAccount
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate

// What the Plan screens have typed into them. Nothing is saved from any of these until Save.

/** What a planned item pays. */
enum class PlannedKind { BILL, CARD, REPAYMENT }

/** A planned item as typed. */
data class PlannedDraft(
    /** 0 for a new one. */
    val id: Long = 0,
    val name: String = "",
    val amount: String = "",
    /** Days since 1970-01-01. For a saved item, the next one still to pay. */
    val due: Long,
    val repeat: Repeat = Repeat.MONTHLY,
    /** A payment to a card, not a bill. */
    val card: Boolean = false,
    /** A repayment of a loan, not a bill. */
    val repayment: Boolean = false,
    val accountId: Long? = null,
    val categoryId: Long? = null,
    val cardId: Long? = null,
    /** The saved first date, and the date and repeat it was opened with, so that an untouched item is kept. */
    val savedFirst: Long? = null,
    val shownDue: Long? = null,
    val savedRepeat: Repeat? = null,
    /** For a repayment: who is paid back. */
    val lenderId: Long? = null,
    /** For a repayment: how much of the amount is interest. */
    val interest: String = "",
) : Serializable {

    val kind: PlannedKind
        get() = when {
            repayment -> PlannedKind.REPAYMENT
            card -> PlannedKind.CARD
            else -> PlannedKind.BILL
        }

    /** Where it can be paid from. A card can pay a bill, but not another card or a loan. */
    fun accountChoices(accounts: List<AccountRow>): List<AccountRow> = accounts
        .filter { it.kind.isMoney || !card && !repayment && it.kind == AccountKind.CREDIT_CARD }
        .sortedBy { it.kind }

    fun cardChoices(accounts: List<AccountRow>): List<AccountRow> =
        accounts.filter { it.kind == AccountKind.CREDIT_CARD }

    fun categoryChoices(accounts: List<AccountRow>): List<AccountRow> =
        accounts.filter { it.kind == AccountKind.EXPENSE && (!it.hidden || it.id == categoryId) }

    /** Another kind of payment, keeping an account only if it still fits. */
    fun asKind(kind: PlannedKind, accounts: List<AccountRow>): PlannedDraft {
        val changed = copy(card = kind == PlannedKind.CARD, repayment = kind == PlannedKind.REPAYMENT)
        return changed.copy(accountId = accountId?.takeIf { id -> changed.accountChoices(accounts).any { it.id == id } })
    }

    /** What to save. Throws [IllegalArgumentException] with a message to show. */
    fun toRow(): PlannedRow {
        // A repayment left without a name gets the person's when it is saved.
        require(repayment || name.isNotBlank()) { "Give it a name." }
        val cents = requireNotNull(parseCentavos(amount)) { "Type the amount like 1,250.50." }
        val from = requireNotNull(accountId) { "Choose an account." }
        // Opened on its next date and left alone, it keeps counting from its first one. With a new repeat it
        // starts over from the date shown, or dates long past would turn up as overdue.
        val untouched = due == shownDue && repeat == savedRepeat
        val first = if (savedFirst != null && untouched) savedFirst else due
        if (repayment) {
            val extra = requireNotNull(parseCentavos(interest)) { "Type the interest like 15.00." }
            require(extra <= cents) { "The interest cannot be more than the amount." }
            return PlannedRow(
                id = id,
                name = name.trim(),
                amount = cents,
                firstDue = first,
                repeats = repeat.code,
                accountId = from,
                lenderId = requireNotNull(lenderId) { "Choose who you owe." },
                interest = extra.takeIf { it > 0 },
            )
        }
        return PlannedRow(
            id = id,
            name = name.trim(),
            amount = cents,
            firstDue = first,
            repeats = repeat.code,
            accountId = from,
            categoryId = if (card) null else requireNotNull(categoryId) { "Choose a category." },
            cardId = if (card) requireNotNull(cardId) { "Choose the card." } else null,
        )
    }
}

/** A new bill. The category starts on Bills, and an account is filled in only when there is one. */
fun newPlanned(accounts: List<AccountRow>, today: LocalDate) = PlannedDraft(
    due = today.toEpochDay(),
    categoryId = accounts.find { it.kind == AccountKind.EXPENSE && !it.hidden && it.isStarter("Bills") }?.id,
    accountId = accounts.singleOrNull { it.kind.isMoney }?.id,
)

/** The form for changing a saved item. [next] is its next date still to pay, if there is one. */
fun PlannedRow.toPlannedDraft(next: LocalDate?): PlannedDraft {
    val shown = next?.toEpochDay() ?: firstDue
    return PlannedDraft(
        id = id,
        name = name,
        amount = plainAmount(amount),
        due = shown,
        repeat = Repeat.of(repeats),
        card = cardId != null,
        repayment = lenderId != null,
        lenderId = lenderId,
        interest = interest?.let(::plainAmount).orEmpty(),
        accountId = accountId,
        categoryId = categoryId,
        cardId = cardId,
        savedFirst = firstDue,
        shownDue = shown,
        savedRepeat = Repeat.of(repeats),
    )
}

/** The entry that paying [item] would make, dated [today]. The owner checks it before it is saved. */
fun payingDraft(item: PlannedRow, today: LocalDate) = EntryDraft(
    date = today.toEpochDay(),
    type = when {
        item.lenderId != null -> EntryType.REPAY
        item.cardId != null -> EntryType.TRANSFER
        else -> EntryType.EXPENSE
    },
    amount = plainAmount(item.amount),
    accountId = item.accountId,
    toId = item.cardId,
    categoryId = item.categoryId,
    note = item.name,
    personId = item.lenderId,
    interest = item.interest?.let(::plainAmount).orEmpty(),
)

/**
 * The payment of a card that shows by itself, to check before saving. The account is the one usually used
 * to pay this card, or the only one. Otherwise the owner picks.
 */
fun Book.cardDraft(due: Due, today: LocalDate): EntryDraft {
    val draft = payingDraft(due.item, today).copy(accountId = null, note = "")
    val choices = draft.accountChoices(accounts)
    val account = choices.singleOrNull()?.id
        ?: guessAccount(EntryType.TRANSFER, "", null, draft.toId, choices, entries)
    return draft.copy(accountId = account)
}

/**
 * The income to record when pay arrives. The amount is left to the owner, as it changes. The account is the
 * one salaries usually go into, or the only one.
 */
fun Book.payDraft(today: LocalDate): EntryDraft {
    val salary = accounts.find { it.kind == AccountKind.INCOME && !it.hidden && it.isStarter("Salary") }
    val draft = EntryDraft(date = today.toEpochDay(), type = EntryType.INCOME, categoryId = salary?.id, note = "Salary")
    val choices = draft.accountChoices(accounts)
    val account = choices.singleOrNull()?.id
        ?: guessAccount(EntryType.INCOME, "", salary?.id, null, choices, entries)
    return draft.copy(accountId = account)
}

/** A pay date being added to irregular pay, or a payday being moved. */
data class PayDateDraft(
    /** The payday being moved, as days since 1970-01-01. Null when adding a date. */
    val scheduled: Long?,
    /** Days since 1970-01-01. */
    val date: Long,
) : Serializable

/** How a payday's money is split, as typed. Spending is what is left of the pay. */
data class SplitDraft(
    /** The entry that recorded the pay. */
    val transactionId: Long,
    val pay: Long,
    val bills: String = "",
    val family: String = "",
    val savings: String = "",
    /** What is planned before the next payday, to help fill it in. */
    val plannedBills: Long = 0,
    val plannedFamily: Long = 0,
    /** The goal the savings are set aside for. Null keeps them a note, as everything else here is. */
    val goalId: Long? = null,
) : Serializable {

    /** Below zero when more than the pay is named. Null if something typed is not an amount. */
    fun spending(): Long? {
        val parts = listOf(bills, family, savings).map { parseCentavos(it) ?: return null }
        return pay - parts.sum()
    }

    /** What to save. Throws [IllegalArgumentException] with a message to show. */
    fun toRow(): SplitRow {
        val rest = requireNotNull(spending()) { "Type each amount like 1,250.50." }
        require(rest >= 0) { "That is ${formatPesos(-rest)} more than the pay." }
        return SplitRow(
            transactionId = transactionId,
            bills = requireNotNull(parseCentavos(bills)),
            family = requireNotNull(parseCentavos(family)),
            savings = requireNotNull(parseCentavos(savings)),
            spending = rest,
        )
    }

    /** Saves the split, and sets the savings aside if a goal was picked. */
    fun save(store: Store) = store.saveSplit(toRow(), goalId)
}

/**
 * The split to start from once the pay is recorded: the last one, or for the first time what is planned
 * before the next payday.
 */
fun Book.startSplit(transactionId: Long, pay: Long, today: LocalDate): SplitDraft {
    val family = accounts.find { it.kind == AccountKind.EXPENSE && it.isStarter("Family") }
    val due = upcoming(today).before.filter { it.item.cardId == null }
    val (toFamily, toBills) = due.partition { family != null && it.item.categoryId == family.id }
    val plannedFamily = toFamily.sumOf { it.item.amount }
    val plannedBills = toBills.sumOf { it.item.amount }

    fun text(amount: Long) = if (amount == 0L) "" else plainAmount(amount)
    val last = plans.split
    // The goal the last savings went to, while it is still open.
    val lastGoal = plans.goalMoves.find { last != null && it.transactionId == last.transactionId }
        ?.let { move -> goals().find { it.goal.id == move.goalId && it.open }?.goal?.id }
    return SplitDraft(
        transactionId = transactionId,
        pay = pay,
        bills = text(last?.bills ?: plannedBills),
        family = text(last?.family ?: plannedFamily),
        savings = text(last?.savings ?: 0L),
        plannedBills = plannedBills,
        plannedFamily = plannedFamily,
        goalId = lastGoal,
    )
}
