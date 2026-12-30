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
import com.supertaku.gamachan.engine.SystemAccounts
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate

/** What the entry form can save. [OPENING] is only for changing an opening balance. */
enum class EntryType(@StringRes val label: Int) {
    EXPENSE(R.string.type_expense),
    INCOME(R.string.type_income),
    TRANSFER(R.string.type_transfer),
    REFUND(R.string.type_refund),
    OPENING(R.string.kind_opening_balance),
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
) : Serializable {

    /** The accounts that fit this type, cash first. */
    fun accountChoices(accounts: List<AccountRow>): List<AccountRow> = accounts
        .filter {
            when (type) {
                EntryType.EXPENSE, EntryType.REFUND -> it.kind.isMoney || it.kind == AccountKind.CREDIT_CARD
                EntryType.INCOME, EntryType.TRANSFER -> it.kind.isMoney
                EntryType.OPENING -> it.id == accountId
            }
        }
        .sortedBy { it.kind }

    /** Where a transfer can go: any other money account, or a card to pay it. */
    fun toChoices(accounts: List<AccountRow>): List<AccountRow> = accounts
        .filter { (it.kind.isMoney || it.kind == AccountKind.CREDIT_CARD) && it.id != accountId }
        .sortedBy { it.kind }

    fun categoryChoices(accounts: List<AccountRow>): List<AccountRow> = when (type) {
        EntryType.EXPENSE, EntryType.REFUND -> accounts.filter { it.kind == AccountKind.EXPENSE }
        EntryType.INCOME -> accounts.filter { it.kind == AccountKind.INCOME }
        EntryType.TRANSFER, EntryType.OPENING -> emptyList()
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

    /** What to record. Throws [IllegalArgumentException] with a message to show. */
    fun toEvent(accounts: List<AccountRow>): Event {
        val cents = requireNotNull(parseCentavos(amount)) { "Type the amount like 1,250.50." }

        fun find(id: Long?, missing: String): Account =
            if (id == SystemAccounts.FEES.id) {
                SystemAccounts.FEES
            } else {
                val row = requireNotNull(accounts.find { it.id == id }) { missing }
                Account(row.id, row.kind)
            }
        fun account() = find(accountId, "Choose an account.")
        fun category() = find(categoryId, "Choose a category.")

        return when (type) {
            EntryType.EXPENSE -> {
                val from = account()
                if (from.kind == AccountKind.CREDIT_CARD) {
                    Event.CardPurchase(from, category(), cents)
                } else {
                    Event.Expense(from, category(), cents)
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
        }
    }

    /**
     * Saves a new entry or the change to one, and says what it did. Throws [IllegalArgumentException] with
     * a message to show.
     */
    fun save(store: Store, today: LocalDate = LocalDate.now()): Change {
        val event = toEvent(store.accounts())
        val day = LocalDate.ofEpochDay(date)
        if (id == null) return Change(store.add(day, event, note, today).id)
        // Read and changed in one step, so that what is kept for Undo is what was replaced.
        return store.together {
            val before = store.entry(id)
            store.edit(id, day, event, note, today)
            Change(id, before)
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
        // Below zero is only for a paluwagan, which the form cannot type yet.
        is Event.OpeningBalance ->
            if (event.amount > 0) filled(EntryType.OPENING, event.amount, event.account) else null
        else -> null
    }
}
