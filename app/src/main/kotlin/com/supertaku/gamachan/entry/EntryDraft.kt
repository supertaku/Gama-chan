package com.supertaku.gamachan.entry

import androidx.annotation.StringRes
import com.supertaku.gamachan.R
import com.supertaku.gamachan.budgets.saidFor
import com.supertaku.gamachan.budgets.unclearFor
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.data.NO_BUDGET
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.addToGoal
import com.supertaku.gamachan.data.count
import com.supertaku.gamachan.data.demand
import com.supertaku.gamachan.data.demandNotNull
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.data.randomCategory
import com.supertaku.gamachan.data.tieToGoal
import com.supertaku.gamachan.engine.AMOUNT_IS_ZERO
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Ledger
import com.supertaku.gamachan.engine.Shares
import com.supertaku.gamachan.engine.SystemAccounts
import com.supertaku.gamachan.engine.sharesOf
import com.supertaku.gamachan.goals.goalsIn
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate
import java.time.YearMonth

/** The most months an installment can be typed with. */
private const val MOST_MONTHS = 120

/**
 * What the entry form can save. [OPENING] is only for changing an opening balance. [CHARGE] and [RUNNING]
 * belong to a card and are reached from it. The loans have a [person], on the side of the loan given here.
 */
enum class EntryType(@StringRes val label: Int, val person: AccountKind? = null) {
    EXPENSE(R.string.type_expense),
    INCOME(R.string.type_income),
    TRANSFER(R.string.type_transfer),
    REFUND(R.string.type_refund),
    OPENING(R.string.kind_opening_balance),
    CHARGE(R.string.kind_card_charge),
    RUNNING(R.string.kind_running_installment),

    /** A loan, before the owner has said what happened. It cannot be saved. */
    LOAN(R.string.loan),
    BORROW(R.string.kind_borrow, AccountKind.I_OWE),
    REPAY(R.string.kind_repay, AccountKind.I_OWE),
    LEND(R.string.kind_lend, AccountKind.OWES_ME),
    COLLECT(R.string.kind_collect, AccountKind.OWES_ME),
    GIVE_UP(R.string.kind_give_up, AccountKind.OWES_ME),

    /** I put it on my card, and they owe me. */
    CARD_FOR(R.string.kind_card_for_someone, AccountKind.OWES_ME),

    /** A loan that was already running: an opening balance, not money that moves now. */
    OWED_BY_ME(R.string.kind_owed_by_me, AccountKind.I_OWE),
    OWED_TO_ME(R.string.kind_owed_to_me, AccountKind.OWES_ME),
    ;

    val isLoan: Boolean get() = this == LOAN || person != null

    /** Whether someone not yet on this side of a loan can be named. The others need a loan first. */
    val addsPerson: Boolean
        get() = this == LOAN || this == BORROW || this == LEND || this == CARD_FOR ||
            this == OWED_BY_ME || this == OWED_TO_ME

    /** Whether it comes out of, or goes into, one of the owner's accounts or cards. */
    val hasAccount: Boolean
        get() = this != LOAN && this != GIVE_UP && this != OWED_BY_ME && this != OWED_TO_ME

    /** Money handed to someone who will give it back. */
    val lends: Boolean get() = this == LEND || this == CARD_FOR

    companion object {
        /** The everyday ones. */
        val PICKED = listOf(EXPENSE, INCOME, TRANSFER, REFUND)

        /** What the form asks first. A refund is a switch in income. */
        val ROW = listOf(EXPENSE, INCOME, TRANSFER, LOAN)

        /** What can have happened with a loan. Lent with a credit card is [CARD_FOR], by the account picked. */
        val LOANS = listOf(LEND, BORROW, REPAY, COLLECT)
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
    /** For something paid in installments, the price. It may be left empty when [monthly] is typed. */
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
    /** An expense on a card that is paid in more than one payment. */
    val installment: Boolean = false,
    /**
     * How many payments there are, the ones made included. For a purchase on pay later "1" is said too, as
     * nothing is picked for the owner there.
     */
    val months: String = "",
    /** What is paid each month. Left empty, it is an even part of [amount]. */
    val monthly: String = "",
    /** For a running installment: how many were paid before it was recorded. */
    val paid: String = "",
    /** The month of the first payment to make, such as 2027-01. For a purchase it is the next month until picked. */
    val firstMonth: String? = null,
    /** The day it was cancelled or paid off, as days since 1970-01-01. Only ever what the owner marked. */
    val endedOn: Long? = null,
    /** For a new running installment: also lower the card's opening balance. Off unless the owner turns it on. */
    val lowerOpening: Boolean = false,
    /** For a loan: the saved person picked. Their name finds them on whichever side this entry needs. */
    val personId: Long? = null,
    /** For a loan: a name typed instead of picking one. */
    val newName: String = "",
    /** For a repayment: how much of [amount] is interest. */
    val interest: String = "",
    /** Kept so that changing a repayment does not move its interest to another category. */
    val interestCategoryId: Long = SystemAccounts.INTEREST.id,
    /**
     * For a new transfer: the goal whose money this is. For money that came in: the goal it is added to.
     */
    val goalId: Long? = null,
    /** Whether that money of a goal goes on being saved for it where it goes. Without this it is used. */
    val keepsGoal: Boolean = false,
    /** For a new expense: the balance correction to lower by it, once the owner turns that on. */
    val lowerCorrectionId: Long? = null,
    /** The budget it counts in, or NO_BUDGET. Null until the owner says so, which is only asked when it is unclear. */
    val budgetId: Long? = null,
) : Serializable {

    /** The name of the person on a loan, typed or picked. Empty until there is one. */
    fun personName(accounts: List<AccountRow>): String =
        newName.trim().ifEmpty { accounts.find { it.id == personId }?.name?.trim().orEmpty() }

    /** The saved person of that name on the side of the loan this entry needs, if there is one. */
    fun personRow(accounts: List<AccountRow>): AccountRow? {
        val name = personName(accounts)
        return accounts.find { it.kind == type.person && it.name.trim().equals(name, ignoreCase = true) }
    }

    /** The accounts that fit this type, cash first. A closed one is only there when it is the one already picked. */
    fun accountChoices(accounts: List<AccountRow>): List<AccountRow> = accounts
        .filter {
            when (type) {
                // A loan not yet explained keeps an account or card that was typed.
                EntryType.EXPENSE, EntryType.REFUND, EntryType.LOAN ->
                    it.kind.isMoney || it.kind.isCard
                EntryType.INCOME, EntryType.TRANSFER, EntryType.BORROW, EntryType.REPAY, EntryType.LEND,
                EntryType.COLLECT,
                -> it.kind.isMoney
                EntryType.OPENING -> it.id == accountId
                EntryType.CHARGE, EntryType.RUNNING, EntryType.CARD_FOR -> it.kind.isCard
                EntryType.GIVE_UP, EntryType.OWED_BY_ME, EntryType.OWED_TO_ME -> false
            }
        }
        .filter { !it.hidden || it.id == accountId }
        .sortedBy { it.kind }

    /** Where a transfer can go: any other money account, or a card to pay it. */
    fun toChoices(accounts: List<AccountRow>): List<AccountRow> = accounts
        .filter { (it.kind.isMoney || it.kind.isCard) && it.id != accountId && (!it.hidden || it.id == toId) }
        .sortedBy { it.kind }

    /** A hidden category is only there when it is the one already picked. */
    fun categoryChoices(accounts: List<AccountRow>): List<AccountRow> = when (type) {
        EntryType.EXPENSE, EntryType.REFUND, EntryType.RUNNING, EntryType.GIVE_UP ->
            accounts.filter { it.kind == AccountKind.EXPENSE && (!it.hidden || it.id == categoryId) }
        EntryType.INCOME -> accounts.filter { it.kind == AccountKind.INCOME && (!it.hidden || it.id == categoryId) }
        // A card fee or interest has its own two choices, which are the app's own categories.
        EntryType.TRANSFER, EntryType.OPENING, EntryType.CHARGE, EntryType.LOAN, EntryType.BORROW,
        EntryType.REPAY, EntryType.LEND, EntryType.COLLECT, EntryType.CARD_FOR, EntryType.OWED_BY_ME,
        EntryType.OWED_TO_ME,
        -> emptyList()
    }

    /** [accountChoices], and the cards too for money lent: paying for someone with a card is lending it. */
    fun accountOptions(accounts: List<AccountRow>): List<AccountRow> =
        if (type.lends) copy(type = EntryType.LOAN).accountChoices(accounts) else accountChoices(accounts)

    /** Another account or card. What was chosen for the one before goes with it. */
    fun withAccount(id: Long, accounts: List<AccountRow>): EntryDraft {
        val card = accounts.find { it.id == id }?.kind?.isCard == true
        return copy(
            type = if (!type.lends) type else if (card) EntryType.CARD_FOR else EntryType.LEND,
            accountId = id,
            // A transfer cannot go back to where it came from.
            toId = toId.takeIf { it != id },
            lowerOpening = lowerOpening && id == accountId,
        )
    }

    /** Another category. The budget picked was one of the category before. */
    fun withCategory(id: Long?): EntryDraft = copy(categoryId = id, budgetId = budgetId.takeIf { id == categoryId })

    /** Another type, keeping only the choices that still fit it. */
    fun withType(type: EntryType, accounts: List<AccountRow>): EntryDraft {
        val card = accounts.find { it.id == accountId }?.kind?.isCard == true
        val changed = copy(type = if (type == EntryType.LEND && card) EntryType.CARD_FOR else type)
        return changed.copy(
            accountId = accountId?.takeIf { id -> changed.accountChoices(accounts).any { it.id == id } },
            categoryId = categoryId?.takeIf { id -> changed.categoryChoices(accounts).any { it.id == id } },
            // Money that came in is in no budget.
            budgetId = budgetId.takeIf { type != EntryType.INCOME },
            goalId = goalId.takeIf { type == this.type },
        )
    }

    /** A fee is only for a transfer between money accounts, not for paying a card. */
    fun takesFee(accounts: List<AccountRow>): Boolean =
        type == EntryType.TRANSFER && accounts.find { it.id == toId }?.kind?.isMoney == true

    /** True when this is an expense on a card, the only thing that can be paid in installments. */
    fun onCard(accounts: List<AccountRow>): Boolean =
        type == EntryType.EXPENSE && accounts.find { it.id == accountId }?.kind?.isCard == true

    /** Whether it is still to be said how many payments something bought on a card is paid in. */
    fun paymentsMissing(accounts: List<AccountRow>): Boolean = onCard(accounts) && if (installment) {
        monthCount() == null
    } else {
        // A credit card is paid at once unless said otherwise. Pay later may be either.
        months.isBlank() && accounts.find { it.id == accountId }?.kind == AccountKind.PAY_LATER
    }

    /** What the payments still to make add up to, or null until enough is typed properly. */
    fun total(): Long? {
        val count = paymentsLeft() ?: return null
        val price = parseCentavos(amount)?.takeIf { it > 0 }
        if (monthly.isBlank()) return price
        val each = parseCentavos(monthly)?.takeIf { it > 0 } ?: return null
        // An even part of the price is the price, and the odd centavos are not lost.
        return if (price != null && sharesOf(price, count).each == each) price else Math.multiplyExact(each, count.toLong())
    }

    /** What a month comes to, or null until enough is typed properly. */
    fun shares(): Shares? = total()?.let { sharesOf(it, paymentsLeft() ?: return null) }

    /** The month of the first payment to make. Only for a purchase is there one before the owner picks. */
    fun firstPayment(): YearMonth? = firstMonth?.let(YearMonth::parse)
        ?: YearMonth.from(LocalDate.ofEpochDay(date)).plusMonths(1).takeIf { type == EntryType.EXPENSE }

    private fun monthCount(): Int? = months.trim().toIntOrNull()?.takeIf { it in 1..MOST_MONTHS }

    private fun paidCount(): Int? = if (type != EntryType.RUNNING || paid.isBlank()) 0 else paid.trim().toIntOrNull()

    private fun paymentsLeft(): Int? = monthCount()?.let { it - (paidCount() ?: return null) }?.takeIf { it > 0 }

    /**
     * What to record. Throws [IllegalArgumentException] with a message to show. A repayment also needs
     * [ledger], to split what was paid. A new person has to be saved first: see [eventIn].
     */
    fun toEvent(accounts: List<AccountRow>, ledger: Ledger? = null): Event {
        demand(type != EntryType.LOAN, Spot.LOAN) { "Choose what happened with this loan." }
        val cents = demandNotNull(parseCentavos(amount), Spot.AMOUNT) {
            if (installment || type == EntryType.RUNNING) "Type the price like 1,250.50." else "Type the amount like 1,250.50."
        }

        // It is the first field, so it is asked for first. The engine refuses it for the others.
        val first = type == EntryType.EXPENSE && !installment || type == EntryType.INCOME || type == EntryType.TRANSFER
        demand(cents > 0 || !first, Spot.AMOUNT) { AMOUNT_IS_ZERO }

        fun find(id: Long?, missing: String, spot: Spot = Spot.CATEGORY): Account = when (id) {
            SystemAccounts.FEES.id -> SystemAccounts.FEES
            SystemAccounts.INTEREST.id -> SystemAccounts.INTEREST
            else -> {
                val row = demandNotNull(accounts.find { it.id == id }, spot) { missing }
                Account(row.id, row.kind)
            }
        }
        fun account() = find(accountId, "Choose an account.", Spot.ACCOUNT)
        fun category() = find(categoryId, "Choose a category.")
        fun count(): Int {
            demandNotNull(monthCount(), Spot.PAYMENTS) { "Type how many payments, from 1 to $MOST_MONTHS." }
            return demandNotNull(paymentsLeft(), Spot.PAID) { "The payments already made must be fewer than all of them." }
        }
        fun totalOwed(): Long {
            demandNotNull(parseCentavos(monthly), Spot.MONTHLY) { "Type what is paid each month like 1,250.50." }
            demand(monthly.isNotBlank() || cents > 0, Spot.MONTHLY) { "Type what is paid each month." }
            return demandNotNull(total(), Spot.MONTHLY) { "What is paid each month must be more than zero." }
        }
        fun ended() = endedOn?.let(LocalDate::ofEpochDay)?.also {
            require(it.toEpochDay() >= date) { "It cannot end before its date." }
        }
        fun person(): Account {
            val row = demandNotNull(personRow(accounts), Spot.PERSON) {
                when (type) {
                    EntryType.REPAY -> "Choose who you are paying back. If they are not listed, record the loan first."
                    EntryType.COLLECT, EntryType.GIVE_UP ->
                        "Choose who owes you. If they are not listed, record the loan first."
                    else -> "Choose who, or type a name."
                }
            }
            return Account(row.id, row.kind)
        }

        return when (type) {
            EntryType.EXPENSE -> {
                val from = account()
                if (!from.kind.isCard) {
                    Event.Expense(from, category(), cents)
                } else if (!installment) {
                    demand(!paymentsMissing(accounts), Spot.PAYMENTS) { "Choose how many payments." }
                    Event.CardPurchase(from, category(), cents)
                } else {
                    val first = checkNotNull(firstPayment())
                    demand(first >= YearMonth.from(LocalDate.ofEpochDay(date)), Spot.FIRST_PAYMENT) {
                        "The first payment cannot be before the month of the purchase."
                    }
                    val count = count()
                    Event.InstallmentPurchase(from, category(), totalOwed(), count, first, ended())
                }
            }
            EntryType.INCOME -> Event.Income(account(), category(), cents)
            EntryType.TRANSFER -> {
                val from = account()
                val to = find(toId, "Choose where it goes.", Spot.TO)
                if (to.kind.isCard) {
                    Event.CardPayment(from, to, cents)
                } else {
                    val feeCents = demandNotNull(parseCentavos(fee), Spot.FEE) { "Type the fee like 15.00." }
                    Event.Transfer(from, to, cents, feeCents, find(feeCategoryId, "Choose a category."))
                }
            }
            EntryType.REFUND -> Event.Refund(account(), category(), cents)
            EntryType.OPENING -> Event.OpeningBalance(account(), cents)
            EntryType.CHARGE -> Event.CardCharge(account(), find(categoryId, "Choose fee or interest."), cents)
            EntryType.RUNNING -> {
                val count = count()
                Event.RunningInstallment(
                    account(),
                    category(),
                    totalOwed(),
                    count,
                    demandNotNull(firstPayment(), Spot.FIRST_PAYMENT) { "Choose the month of the next payment." },
                    ended(),
                    paidCount() ?: 0,
                )
            }
            // Turned away above.
            EntryType.LOAN -> error("A loan with nothing chosen")
            EntryType.BORROW -> Event.Borrow(account(), person(), cents)
            EntryType.REPAY -> repayment(account(), person(), cents, ledger) { id, missing -> find(id, missing) }
            EntryType.LEND -> Event.Lend(account(), person(), cents)
            EntryType.COLLECT -> Event.Collect(account(), person(), cents)
            EntryType.GIVE_UP -> Event.GiveUpLoan(person(), category(), cents)
            EntryType.CARD_FOR -> Event.CardPurchaseForSomeone(account(), person(), cents)
            EntryType.OWED_BY_ME, EntryType.OWED_TO_ME -> Event.OpeningBalance(person(), cents)
        }
    }

    // Interest typed is interest. The rest pays the loan down, and anything over what is left is interest too.
    private fun repayment(
        from: Account,
        lender: Account,
        paid: Long,
        ledger: Ledger?,
        find: (Long?, String) -> Account,
    ): Event.Repay {
        val extra = demandNotNull(parseCentavos(interest), Spot.INTEREST) { "Type the interest like 15.00." }
        demand(extra <= paid, Spot.INTEREST) { "The interest cannot be more than what was paid." }
        val category = find(interestCategoryId, "Choose a category.")
        if (extra == paid) return Event.Repay(from, lender, 0, extra, category)
        val split = checkNotNull(ledger) { "A repayment is split against the loan" }
            .repayment(from, lender, paid - extra, LocalDate.ofEpochDay(date), category, editing = id)
        return split.copy(interest = split.interest + extra)
    }

    /**
     * [toEvent] with what [store] holds, saving a new person first. Call it inside [Store.together], so that
     * a refused entry leaves nobody behind.
     */
    fun eventIn(store: Store): Event {
        val kind = type.person
        if (kind != null && type.addsPerson) {
            val name = personName(store.accounts())
            if (name.isNotEmpty()) store.person(kind, name)
        }
        return toEvent(store.accounts(), if (type == EntryType.REPAY) store.ledger() else null)
    }

    /**
     * Saves a new entry or the change to one, and says what it did, for Undo. Throws
     * [IllegalArgumentException] with a message to show, having saved nothing.
     */
    fun save(store: Store, today: LocalDate = LocalDate.now()): List<Change> = store.together {
        val saved = saveEntry(store, today)
        saved + store.lowerCorrections(listOfNotNull(countedAlready(store.snapshot())), today)
    }

    /**
     * With no category picked, the one the app has for that. What was spent is then in no budget. Call it inside
     * [Store.together], as that category may have to be made.
     */
    internal fun withSomeCategory(store: Store): EntryDraft = when {
        categoryId != null -> this
        type == EntryType.INCOME -> copy(categoryId = store.randomCategory(AccountKind.INCOME).id)
        type == EntryType.EXPENSE || type == EntryType.REFUND ->
            copy(categoryId = store.randomCategory(AccountKind.EXPENSE).id, budgetId = NO_BUDGET)
        else -> this
    }

    /** [save] without the correction, for when several entries may lower the same one together. */
    internal fun saveEntry(store: Store, today: LocalDate): List<Change> = store.together {
        val some = withSomeCategory(store)
        if (some != this) return@together some.saveEntry(store, today)
        val event = eventIn(store)
        val day = LocalDate.ofEpochDay(date)
        val end = (event as? Event.Installment)?.endedOn
        require(end == null || end <= today) { "The end date cannot be in the future" }
        if (id == null) {
            demand(!store.plans().budgets.unclearFor(this), Spot.BUDGET) { "Choose which budget it counts in." }
            val added = Change(store.add(day, event, note, today, store.plans().budgets.saidFor(this)).id)
            // Only a goal the form still offered, which it does not once another account is picked.
            if (goalId != null && event is Event.Transfer) {
                val offered = store.snapshot().goalsIn(event.from.id).any { it.goal.id == goalId }
                if (offered) store.tieToGoal(added.id, goalId, keepsGoal)
            }
            if (goalId != null && event is Event.Income) store.addToGoal(added.id, goalId)
            val lowered = if (lowerOpening && event is Event.RunningInstallment) {
                store.lowerOpening(event.card.id, event.amountLeft, today)
            } else {
                null
            }
            listOfNotNull(lowered, added)
        } else {
            // Read and changed in one step, so that what is kept for Undo is what was replaced.
            val before = store.entry(id)
            store.edit(id, day, event, note, today, store.plans().budgets.saidFor(this))
            listOf(Change(id, before))
        }
    }
}

/** The form filled in to change this entry, or null if it can only be looked at and deleted. */
fun Entry.toDraft(): EntryDraft? {
    val base = EntryDraft(date = transaction.date.toEpochDay(), id = transaction.id, note = note, budgetId = budgetId)

    fun filled(type: EntryType, amount: Long, account: Account, category: Account? = null) =
        base.copy(type = type, amount = plainAmount(amount), accountId = account.id, categoryId = category?.id)
            // The app's own categories cannot be picked in the form.
            .takeIf { category == null || category.id > 0 }

    fun loan(type: EntryType, amount: Long, person: Account, account: Account? = null, category: Account? = null) =
        base.copy(
            type = type,
            amount = plainAmount(amount),
            accountId = account?.id,
            personId = person.id,
            categoryId = category?.id,
        ).takeIf { category == null || category.id > 0 }

    return when (val event = transaction.event) {
        is Event.Expense -> filled(EntryType.EXPENSE, event.amount, event.from, event.category)
        is Event.CardPurchase -> filled(EntryType.EXPENSE, event.amount, event.card, event.category)
            ?.copy(months = if (event.card.kind == AccountKind.PAY_LATER) "1" else "")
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
                monthly = plainAmount(sharesOf(event.total, event.months).each),
                firstMonth = event.firstShareMonth(transaction.date).toString(),
                endedOn = event.endedOn?.toEpochDay(),
            )
        is Event.RunningInstallment ->
            filled(EntryType.RUNNING, event.amountLeft, event.card, event.category)?.copy(
                months = (event.monthsPaid + event.monthsLeft).toString(),
                paid = event.monthsPaid.toString(),
                monthly = plainAmount(sharesOf(event.amountLeft, event.monthsLeft).each),
                firstMonth = event.firstMonth.toString(),
                endedOn = event.endedOn?.toEpochDay(),
            )
        is Event.Borrow -> loan(EntryType.BORROW, event.amount, event.lender, event.to)
        is Event.Repay ->
            loan(EntryType.REPAY, Math.addExact(event.principal, event.interest), event.lender, event.from)?.copy(
                interest = if (event.interest > 0) plainAmount(event.interest) else "",
                interestCategoryId = event.interestCategory.id,
            )
        is Event.Lend -> loan(EntryType.LEND, event.amount, event.borrower, event.from)
        is Event.Collect -> loan(EntryType.COLLECT, event.amount, event.borrower, event.to)
        is Event.GiveUpLoan -> loan(EntryType.GIVE_UP, event.amount, event.borrower, category = event.category)
        is Event.CardPurchaseForSomeone -> loan(EntryType.CARD_FOR, event.amount, event.borrower, event.card)
        // The amount field takes no minus.
        is Event.OpeningBalance -> when {
            event.amount <= 0 -> null
            event.account.kind == AccountKind.I_OWE -> loan(EntryType.OWED_BY_ME, event.amount, event.account)
            event.account.kind == AccountKind.OWES_ME -> loan(EntryType.OWED_TO_ME, event.amount, event.account)
            else -> filled(EntryType.OPENING, event.amount, event.account)
        }
        is Event.BalanceCorrection -> null
    }
}

/** The account or card the last expense was paid from, if it is still offered, or the only one there is. */
fun Book.lastUsed(choices: List<AccountRow>): Long? {
    val ids = choices.map { it.id }.toSet()
    val last = done.filter { it.toDraft()?.takeIf { draft -> draft.type == EntryType.EXPENSE }?.accountId in ids }
        .maxWithOrNull(compareBy({ it.transaction.date }, { it.transaction.id }))
    return last?.toDraft()?.accountId ?: choices.singleOrNull()?.id
}

/**
 * The full form as it opens. The account used last is picked there, in plain sight, unlike when a line is typed: that
 * one is only ever suggested by what was bought.
 */
fun Book?.newEntry(today: LocalDate): EntryDraft {
    val draft = EntryDraft(date = today.toEpochDay())
    return if (this == null) draft else draft.copy(accountId = lastUsed(draft.accountChoices(accounts)))
}
