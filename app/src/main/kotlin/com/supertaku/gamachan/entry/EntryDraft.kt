package com.supertaku.gamachan.entry

import androidx.annotation.StringRes
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Shares
import com.supertaku.gamachan.engine.SystemAccounts
import com.supertaku.gamachan.engine.sharesOf
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate
import java.time.YearMonth

/** The most months an installment can be typed with. */
private const val MOST_MONTHS = 120

/**
 * What the entry form can save. [OPENING] is only for changing an opening balance. [CHARGE] and [RUNNING]
 * belong to a card and are reached from it.
 */
enum class EntryType(@StringRes val label: Int) {
    EXPENSE(R.string.type_expense),
    INCOME(R.string.type_income),
    TRANSFER(R.string.type_transfer),
    REFUND(R.string.type_refund),
    OPENING(R.string.kind_opening_balance),
    CHARGE(R.string.kind_card_charge),
    RUNNING(R.string.kind_running_installment),
    ;

    companion object {
        /** The ones picked in the form itself. */
        val PICKED = listOf(EXPENSE, INCOME, TRANSFER, REFUND)
    }
}

/**
 * The entry form as typed. Nothing is saved from it until the owner taps Save.
 * The owner never has to know a card purchase from an expense: the account decides.
 */
data class EntryDraft(
    /** Days since 1970-01-01. */
    val date: Long,
    /** Null for a new entry. */
    val id: Long? = null,
    val type: EntryType = EntryType.EXPENSE,
    val amount: String = "",
    /** Where the money comes from, or for income and refunds where it goes. */
    val accountId: Long? = null,
    /** Where a transfer goes. */
    val toId: Long? = null,
    val categoryId: Long? = null,
    val fee: String = "",
    /** Kept so that changing a transfer does not move its fee to another category. */
    val feeCategoryId: Long = SystemAccounts.FEES.id,
    val note: String = "",
    /** An expense on a card that is paid in monthly shares. */
    val installment: Boolean = false,
    val months: String = "",
    /** The month of the first share, such as 2027-01. Nothing is picked for the owner. */
    val firstMonth: String? = null,
    /** The day it was cancelled or paid off, as days since 1970-01-01. Only ever what the owner marked. */
    val endedOn: Long? = null,
    /** For a new running installment: also lower the card's opening balance. Off unless the owner turns it on. */
    val lowerOpening: Boolean = false,
) : Serializable {

    /** The accounts that fit this type, cash first. */
    fun accountChoices(accounts: List<AccountRow>): List<AccountRow> = accounts
        .filter {
            when (type) {
                EntryType.EXPENSE, EntryType.REFUND -> it.kind.isMoney || it.kind == AccountKind.CREDIT_CARD
                EntryType.INCOME, EntryType.TRANSFER -> it.kind.isMoney
                EntryType.OPENING -> it.id == accountId
                EntryType.CHARGE, EntryType.RUNNING -> it.kind == AccountKind.CREDIT_CARD
            }
        }
        .sortedBy { it.kind }

    /** Where a transfer can go: any other money account, or a card to pay it. */
    fun toChoices(accounts: List<AccountRow>): List<AccountRow> = accounts
        .filter { (it.kind.isMoney || it.kind == AccountKind.CREDIT_CARD) && it.id != accountId }
        .sortedBy { it.kind }

    fun categoryChoices(accounts: List<AccountRow>): List<AccountRow> = when (type) {
        EntryType.EXPENSE, EntryType.REFUND, EntryType.RUNNING -> accounts.filter { it.kind == AccountKind.EXPENSE }
        EntryType.INCOME -> accounts.filter { it.kind == AccountKind.INCOME }
        // A card fee or interest has its own two choices, which are the app's own categories.
        EntryType.TRANSFER, EntryType.OPENING, EntryType.CHARGE -> emptyList()
    }

    /** Another type, keeping only the choices that still fit it. */
    fun withType(type: EntryType, accounts: List<AccountRow>): EntryDraft {
        val changed = copy(type = type)
        return changed.copy(
            accountId = accountId?.takeIf { id -> changed.accountChoices(accounts).any { it.id == id } },
            categoryId = categoryId?.takeIf { id -> changed.categoryChoices(accounts).any { it.id == id } },
        )
    }

    /** A fee is only for a transfer between money accounts, not for paying a card. */
    fun takesFee(accounts: List<AccountRow>): Boolean =
        type == EntryType.TRANSFER && accounts.find { it.id == toId }?.kind?.isMoney == true

    /** True when this is an expense on a card, the only thing that can be paid in installments. */
    fun onCard(accounts: List<AccountRow>): Boolean =
        type == EntryType.EXPENSE && accounts.find { it.id == accountId }?.kind == AccountKind.CREDIT_CARD

    /** What a month comes to, or null until both the amount and the months are typed properly. */
    fun shares(): Shares? {
        val cents = parseCentavos(amount)?.takeIf { it > 0 } ?: return null
        val count = monthCount() ?: return null
        return sharesOf(cents, count)
    }

    private fun monthCount(): Int? = months.trim().toIntOrNull()?.takeIf { it in 1..MOST_MONTHS }

    /** What to record. Throws [IllegalArgumentException] with a message to show. */
    fun toEvent(accounts: List<AccountRow>): Event {
        val cents = requireNotNull(parseCentavos(amount)) { "Type the amount like 1,250.50." }

        fun find(id: Long?, missing: String): Account = when (id) {
            SystemAccounts.FEES.id -> SystemAccounts.FEES
            SystemAccounts.INTEREST.id -> SystemAccounts.INTEREST
            else -> {
                val row = requireNotNull(accounts.find { it.id == id }) { missing }
                Account(row.id, row.kind)
            }
        }
        fun account() = find(accountId, "Choose an account.")
        fun category() = find(categoryId, "Choose a category.")
        fun count() = requireNotNull(monthCount()) { "Type the months, from 1 to $MOST_MONTHS." }
        fun ended() = endedOn?.let(LocalDate::ofEpochDay)?.also {
            require(it.toEpochDay() >= date) { "It cannot end before its date." }
        }

        return when (type) {
            EntryType.EXPENSE -> {
                val from = account()
                if (from.kind != AccountKind.CREDIT_CARD) {
                    Event.Expense(from, category(), cents)
                } else if (!installment) {
                    Event.CardPurchase(from, category(), cents)
                } else {
                    val first = YearMonth.parse(requireNotNull(firstMonth) { "Choose the first payment month." })
                    require(first >= YearMonth.from(LocalDate.ofEpochDay(date))) {
                        "The first payment cannot be before the month of the purchase."
                    }
                    Event.InstallmentPurchase(from, category(), cents, count(), first, ended())
                }
            }
            EntryType.INCOME -> Event.Income(account(), category(), cents)
            EntryType.TRANSFER -> {
                val from = account()
                val to = find(toId, "Choose where it goes.")
                if (to.kind == AccountKind.CREDIT_CARD) {
                    Event.CardPayment(from, to, cents)
                } else {
                    val feeCents = requireNotNull(parseCentavos(fee)) { "Type the fee like 15.00." }
                    Event.Transfer(from, to, cents, feeCents, find(feeCategoryId, "Choose a category."))
                }
            }
            EntryType.REFUND -> Event.Refund(account(), category(), cents)
            EntryType.OPENING -> Event.OpeningBalance(account(), cents)
            EntryType.CHARGE -> Event.CardCharge(account(), find(categoryId, "Choose fee or interest."), cents)
            EntryType.RUNNING -> Event.RunningInstallment(
                account(),
                category(),
                cents,
                count(),
                YearMonth.parse(requireNotNull(firstMonth) { "Choose the first month not yet paid." }),
                ended(),
            )
        }
    }

    /**
     * Saves a new entry or the change to one, and says what it did, for Undo. Throws
     * [IllegalArgumentException] with a message to show, having saved nothing.
     */
    fun save(store: Store, today: LocalDate = LocalDate.now()): List<Change> = store.together {
        val event = toEvent(store.accounts())
        val day = LocalDate.ofEpochDay(date)
        val end = (event as? Event.Installment)?.endedOn
        require(end == null || end <= today) { "The end date cannot be in the future" }
        if (id == null) {
            val added = Change(store.add(day, event, note, today).id)
            val lowered = if (lowerOpening && event is Event.RunningInstallment) {
                store.lowerOpening(event.card.id, event.amountLeft, today)
            } else {
                null
            }
            listOfNotNull(lowered, added)
        } else {
            // Read and changed in one step, so that what is kept for Undo is what was replaced.
            val before = store.entry(id)
            store.edit(id, day, event, note, today)
            listOf(Change(id, before))
        }
    }
}

/** The form filled in to change this entry, or null if it can only be looked at and deleted. */
fun Entry.toDraft(): EntryDraft? {
    val base = EntryDraft(date = transaction.date.toEpochDay(), id = transaction.id, note = note)

    fun filled(type: EntryType, amount: Long, account: Account, category: Account? = null) =
        base.copy(type = type, amount = plainAmount(amount), accountId = account.id, categoryId = category?.id)
            // The app's own categories cannot be picked in the form.
            .takeIf { category == null || category.id > 0 }

    return when (val event = transaction.event) {
        is Event.Expense -> filled(EntryType.EXPENSE, event.amount, event.from, event.category)
        is Event.CardPurchase -> filled(EntryType.EXPENSE, event.amount, event.card, event.category)
        is Event.Income -> filled(EntryType.INCOME, event.amount, event.to, event.category)
        is Event.Refund -> filled(EntryType.REFUND, event.amount, event.to, event.category)
        is Event.Transfer -> filled(EntryType.TRANSFER, event.amount, event.from)?.copy(
            toId = event.to.id,
            fee = if (event.fee > 0) plainAmount(event.fee) else "",
            feeCategoryId = event.feeCategory.id,
        )
        is Event.CardPayment -> filled(EntryType.TRANSFER, event.amount, event.from)?.copy(toId = event.card.id)
        // Its category is one of the app's own, so it is not checked like the others.
        is Event.CardCharge -> filled(EntryType.CHARGE, event.amount, event.card)?.copy(categoryId = event.category.id)
        is Event.InstallmentPurchase ->
            filled(EntryType.EXPENSE, event.total, event.card, event.category)?.copy(
                installment = true,
                months = event.months.toString(),
                firstMonth = event.firstShareMonth(transaction.date).toString(),
                endedOn = event.endedOn?.toEpochDay(),
            )
        is Event.RunningInstallment ->
            filled(EntryType.RUNNING, event.amountLeft, event.card, event.category)?.copy(
                months = event.monthsLeft.toString(),
                firstMonth = event.firstMonth.toString(),
                endedOn = event.endedOn?.toEpochDay(),
            )
        // Below zero is only for a paluwagan, which the form cannot type yet.
        is Event.OpeningBalance ->
            if (event.amount > 0) filled(EntryType.OPENING, event.amount, event.account) else null
        else -> null
    }
}
