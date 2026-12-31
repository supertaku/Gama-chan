package com.supertaku.gamachan.plan

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.data.demand
import com.supertaku.gamachan.data.demandNotNull
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.lastUsed
import com.supertaku.gamachan.log.guessAccount
import com.supertaku.gamachan.setup.parseCentavos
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
    /** It stops after [payments] of them. */
    val limited: Boolean = false,
    val payments: String = "",
    /** Something paid off bit by bit from the owner's own money. [payments] are then all of them, paid ones too. */
    val installment: Boolean = false,
    /** For an installment: how many are paid already. */
    val paid: String = "",
    /** The bill is another amount each time, and [amount] an estimate. */
    val estimated: Boolean = false,
    /** For a new bill: its closest due date is already paid. */
    val paidAlready: Boolean = false,
) : Serializable {

    val kind: PlannedKind
        get() = when {
            repayment -> PlannedKind.REPAYMENT
            card -> PlannedKind.CARD
            else -> PlannedKind.BILL
        }

    /** Whether the closest due date is saved as already paid. The switch is there only for a new bill that repeats. */
    val closesFirst: Boolean
        get() = paidAlready && id == 0L && kind == PlannedKind.BILL && !installment && repeat != Repeat.ONCE

    /** Where it can be paid from. A card can pay a bill, but not another card or a loan. */
    fun accountChoices(accounts: List<AccountRow>): List<AccountRow> = accounts
        .filter { it.kind.isMoney || !card && !repayment && !installment && it.kind.isCard }
        .filter { !it.hidden || it.id == accountId }
        .sortedBy { it.kind }

    fun cardChoices(accounts: List<AccountRow>): List<AccountRow> =
        accounts.filter { it.kind.isCard && (!it.hidden || it.id == cardId) }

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
        demand(repayment || name.isNotBlank(), Spot.NAME) { "Give it a name." }
        val cents = demandNotNull(parseCentavos(amount), Spot.AMOUNT) { "Type the amount like 1,250.50." }
        val from = demandNotNull(accountId, Spot.ACCOUNT) { "Choose an account." }
        // Opened on its next date and left alone, it keeps counting from its first one. With a new repeat it
        // starts over from the date shown, or dates long past would turn up as overdue.
        val untouched = due == shownDue && repeat == savedRepeat
        val first = if (savedFirst != null && untouched) savedFirst else due
        val before = if (installment) paidAlready() else 0
        val count = if (installment || limited && repeat != Repeat.ONCE) {
            demandNotNull(payments.trim().toIntOrNull()?.takeIf { it > 0 }, Spot.PAYMENTS) { "Type how many payments there are." }
        } else {
            null
        }
        demand(count == null || before < count, Spot.PAID) { "All of them are paid already, so there is nothing left to add." }
        if (repayment) {
            val extra = demandNotNull(parseCentavos(interest), Spot.INTEREST) { "Type the interest like 15.00." }
            demand(extra <= cents, Spot.INTEREST) { "The interest cannot be more than the amount." }
            return PlannedRow(
                id = id,
                name = name.trim(),
                amount = cents,
                firstDue = first,
                repeats = repeat.code,
                accountId = from,
                lenderId = demandNotNull(lenderId, Spot.PERSON) { "Choose who you owe." },
                interest = extra.takeIf { it > 0 },
                payments = count,
            )
        }
        return PlannedRow(
            id = id,
            name = name.trim(),
            amount = cents,
            firstDue = first,
            repeats = repeat.code,
            accountId = from,
            categoryId = if (card) null else demandNotNull(categoryId, Spot.CATEGORY) { "Choose a category." },
            cardId = if (card) demandNotNull(cardId, Spot.CARD) { "Choose the card." } else null,
            payments = count?.minus(before),
            installment = installment,
            paidBefore = before,
            estimated = estimated && kind == PlannedKind.BILL && !installment,
        )
    }

    private fun paidAlready(): Int = if (paid.isBlank()) {
        0
    } else {
        demandNotNull(paid.trim().toIntOrNull()?.takeIf { it >= 0 }, Spot.PAID) { "Type how many are paid already." }
    }
}

/** A new bill, due on [due]. The category starts on Bills, and the account on the last bill's, or the last one used. */
fun Book.newPlanned(due: LocalDate): PlannedDraft {
    val draft = newPlanned(accounts, due)
    val choices = draft.accountChoices(accounts)
    val last = plans.planned.filter { it.cardId == null && it.lenderId == null }.maxByOrNull { it.id }?.accountId
    return draft.copy(accountId = last?.takeIf { id -> choices.any { it.id == id } } ?: lastUsed(choices))
}

/** A new bill with an account filled in only when there is one. */
fun newPlanned(accounts: List<AccountRow>, due: LocalDate) = PlannedDraft(
    due = due.toEpochDay(),
    categoryId = accounts.find { it.kind == AccountKind.EXPENSE && !it.hidden && it.isStarter("Bills") }?.id,
    accountId = accounts.singleOrNull { it.kind.isMoney && !it.hidden }?.id,
)

/** A new installment paid by debit card or in person, a month from now as the first payment often is. */
fun Book.newInstallment(today: LocalDate): PlannedDraft = newPlanned(today.plusMonths(1)).copy(
    installment = true,
    categoryId = null,
).let { draft ->
    draft.copy(accountId = draft.accountId?.takeIf { id -> draft.accountChoices(accounts).any { it.id == id } })
}

/** With what was typed already on the form for an installment on a card. */
fun PlannedDraft.like(typed: EntryDraft): PlannedDraft = copy(
    name = typed.note,
    amount = typed.monthly,
    payments = typed.months.takeIf { typed.installment }.orEmpty(),
    paid = typed.paid,
    categoryId = typed.categoryId,
)

/** The same the other way round. */
fun EntryDraft.like(typed: PlannedDraft): EntryDraft = copy(
    note = typed.name,
    monthly = typed.amount,
    months = typed.payments,
    categoryId = typed.categoryId,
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
        limited = payments != null,
        payments = payments?.plus(paidBefore)?.toString().orEmpty(),
        installment = installment,
        paid = paidBefore.takeIf { it > 0 }?.toString().orEmpty(),
        estimated = estimated,
    )
}

/** The entry that paying [due] would make, from the account its money is set aside in. */
fun Book.payingDraft(due: Due, today: LocalDate): EntryDraft {
    val draft = payingDraft(due.item, today)
    val kept = setAsideFor(due.bill).aside(due.item.amount).places.maxByOrNull { it.value }?.key
    return if (kept == null) draft else draft.copy(accountId = kept)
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
    // A bill is paid at once, also with pay later.
    months = if (item.lenderId == null && item.cardId == null) "1" else "",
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

/** A payment to a card that has none coming up, such as one with no due day. */
fun Book.cardPayment(cardId: Long, amount: Long, today: LocalDate): EntryDraft {
    val draft = EntryDraft(
        date = today.toEpochDay(),
        type = EntryType.TRANSFER,
        amount = if (amount > 0) plainAmount(amount) else "",
        toId = cardId,
    )
    val choices = draft.accountChoices(accounts)
    val account = choices.singleOrNull()?.id ?: guessAccount(EntryType.TRANSFER, "", null, cardId, choices, entries)
    return draft.copy(accountId = account)
}

/**
 * The income to record when pay arrives, with the usual amount or that of the last pay to start with. The account is the one
 * pay goes into, or before that was said the one salaries usually went into.
 */
fun Book.payDraft(today: LocalDate): EntryDraft {
    val salary = accounts.find { it.kind == AccountKind.INCOME && !it.hidden && it.isStarter("Salary") }
    val draft = EntryDraft(
        date = today.toEpochDay(),
        type = EntryType.INCOME,
        amount = expectedPay()?.let(::plainAmount).orEmpty(),
        categoryId = salary?.id,
    )
    val choices = draft.accountChoices(accounts)
    val account = payAccount()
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
