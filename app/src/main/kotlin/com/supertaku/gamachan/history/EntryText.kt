package com.supertaku.gamachan.history

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.data.OwnName
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.SystemAccounts
import com.supertaku.gamachan.ui.MINUS
import com.supertaku.gamachan.ui.capitalized
import com.supertaku.gamachan.ui.formatDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.theme.CategoryLook
import java.time.LocalDate

/** Whether money came in, went out, or only moved. The sign and the colour both come from this. */
enum class Way(val sign: String) {
    IN("+"),
    OUT(MINUS),
    NONE(""),
}

/** Entries whose kind need not be said. */
private val PLAIN_KINDS = setOf(R.string.type_expense, R.string.type_income, R.string.kind_card_purchase)

/** An entry in words. [amount] already carries its sign. */
data class EntryText(val title: String, val detail: String, val amount: String, val way: Way)

/** What the app calls this until the owner gives it another name. */
@get:StringRes
val OwnName.label: Int
    get() = when (this) {
        OwnName.FEES -> R.string.name_fees
        OwnName.INTEREST -> R.string.name_interest
        OwnName.UNTRACKED -> R.string.name_untracked
    }

@Composable
fun ownName(book: Book, own: OwnName): String = book.settings.names[own] ?: stringResource(own.label)

/**
 * Names of every account an entry can point at, the app's own included, by id. [named] is what the owner calls
 * some of the app's own.
 */
fun accountNames(
    resources: Resources,
    accounts: List<AccountRow>,
    named: Map<OwnName, String> = emptyMap(),
): Map<Long, String> {
    val own = mapOf(
        SystemAccounts.OPENING_BALANCE to R.string.kind_opening_balance,
        SystemAccounts.CORRECTION to R.string.name_correction,
        SystemAccounts.UNTRACKED_SPENDING to R.string.name_untracked,
        SystemAccounts.FEES to R.string.name_fees,
        SystemAccounts.INTEREST to R.string.name_interest,
    ).entries.associate { (account, name) -> account.id to resources.getString(name) }
    return own + named.mapKeys { it.key.accountId } + accounts.associate { it.id to it.name }
}

/** Every account and category an entry names, for search and filters. Not the same as its postings. */
fun Event.named(): List<Account> = when (this) {
    is Event.Income -> listOf(to, category)
    is Event.Expense -> listOf(from, category)
    is Event.Transfer -> listOfNotNull(from, to, feeCategory.takeIf { fee > 0 })
    is Event.CardPurchase -> listOf(card, category)
    is Event.CardPayment -> listOf(from, card)
    is Event.CardCharge -> listOf(card, category)
    is Event.InstallmentPurchase -> listOf(card, category)
    is Event.RunningInstallment -> listOf(card, category)
    is Event.Refund -> listOf(to, category)
    is Event.Borrow -> listOf(to, lender)
    is Event.Repay -> listOfNotNull(from, lender, interestCategory.takeIf { interest > 0 })
    is Event.Lend -> listOf(from, borrower)
    is Event.Collect -> listOf(to, borrower)
    is Event.GiveUpLoan -> listOf(borrower, category)
    is Event.CardPurchaseForSomeone -> listOf(card, borrower)
    is Event.BalanceCorrection ->
        listOf(account, if (change < 0) SystemAccounts.UNTRACKED_SPENDING else SystemAccounts.CORRECTION)
    is Event.OpeningBalance -> listOf(account, SystemAccounts.OPENING_BALANCE)
}

/** What an entry was for or came from, or null when money only moved between accounts. */
fun Event.category(): Account? = named().find { it.kind == AccountKind.EXPENSE || it.kind == AccountKind.INCOME }

/** What stands before a record: its category, or what happened when there is none. [looks] comes from `Book.looks`. */
internal fun Event.look(looks: Map<Long, CategoryLook>): CategoryLook = when (this) {
    is Event.Transfer, is Event.CardPayment -> CategoryLook.MOVED
    is Event.Borrow, is Event.Repay, is Event.Lend, is Event.Collect, is Event.CardPurchaseForSomeone -> CategoryLook.LOAN
    is Event.BalanceCorrection, is Event.OpeningBalance -> CategoryLook.BALANCE
    else -> category()?.let { looks[it.id] } ?: CategoryLook.OTHER
}

/** What a day adds up to: money that came in, and what was spent. Both zero or more. */
data class DayMoney(val cameIn: Long, val spent: Long)

/**
 * The money that came in and the money spent in these entries, kept apart as pay would hide the spending. What only
 * moved and what was corrected do not count, and with nothing else there it is null. When more came back than was
 * spent, it came in.
 */
fun dayMoney(entries: List<Entry>): DayMoney? {
    val postings = entries.flatMap { it.transaction.postings }
    val income = postings.filter { it.account.kind == AccountKind.INCOME }
    if (income.isEmpty() && postings.none { it.account.isSpending }) return null
    val cameIn = -income.sumOf { it.amount }
    val spent = spentOn(entries)
    return DayMoney(cameIn - minOf(0L, spent), maxOf(0L, spent))
}

/** "+₱500 · −₱80", or the one there is. */
fun DayMoney.signed(): String = listOf(cameIn, -spent)
    .filter { it != 0L }
    .joinToString(" · ", transform = ::signedPesos)
    .ifEmpty { signedPesos(0L) }

/** "+₱80.00", "−₱80.00", or an empty text when there is no total. */
fun signedPesos(total: Long?): String = when {
    total == null -> ""
    total > 0 -> "+" + formatPesos(total)
    else -> formatPesos(total)
}

/**
 * [names] comes from [accountNames]. A plus is money that came in and a minus money that went out, loans
 * included. Between the owner's own accounts, cards and pay later it only moves, and has no sign.
 */
fun describe(resources: Resources, entry: Entry, names: Map<Long, String>, today: LocalDate): EntryText {
    fun name(account: Account) = names[account.id] ?: resources.getString(R.string.name_unknown)
    fun text(id: Int, vararg values: Any) = resources.getString(id, *values)
    fun move(from: Account, to: Account) = "${name(from)} → ${name(to)}"

    // The words for one kind of entry. [category] stands in for the title when there is no note.
    fun say(
        kind: Int,
        amount: Long,
        where: String,
        way: Way = Way.NONE,
        category: Account? = null,
        heading: String? = null,
        more: String? = null,
    ): EntryText {
        val label = text(kind)
        val usual = heading ?: category?.let(::name) ?: label
        val title = entry.note.ifBlank { usual }.capitalized()
        val named = category?.let(::name)
        val detail = listOfNotNull(
            // The sign and the category say that it is plain spending or income.
            label.takeIf { it != title && (named == null || kind !in PLAIN_KINDS) },
            named?.takeIf { it != title },
            where,
            more,
        ).joinToString(", ")
        return EntryText(title, detail, way.sign + formatPesos(amount), way)
    }

    fun installmentEnd(endedOn: LocalDate?) =
        endedOn?.let { text(R.string.detail_ended, formatDay(resources, it, today)) }

    return when (val event = entry.transaction.event) {
        is Event.Income ->
            say(R.string.type_income, event.amount, name(event.to), Way.IN, event.category)
        is Event.Expense ->
            say(R.string.type_expense, event.amount, name(event.from), Way.OUT, event.category)
        is Event.Transfer -> say(
            R.string.type_transfer,
            event.amount,
            move(event.from, event.to),
            more = if (event.fee > 0) text(R.string.detail_fee, formatPesos(event.fee)) else null,
        )
        is Event.CardPurchase ->
            say(R.string.kind_card_purchase, event.amount, name(event.card), Way.OUT, event.category)
        is Event.CardPayment ->
            say(R.string.kind_card_payment, event.amount, move(event.from, event.card))
        is Event.CardCharge ->
            say(R.string.kind_card_charge, event.amount, name(event.card), Way.OUT, event.category)
        is Event.InstallmentPurchase -> say(
            R.string.kind_installment,
            event.total,
            name(event.card),
            Way.OUT,
            event.category,
            more = listOfNotNull(
                resources.getQuantityString(R.plurals.months, event.months, event.months),
                installmentEnd(event.endedOn),
            ).joinToString(", "),
        )
        is Event.RunningInstallment -> say(
            R.string.kind_running_installment,
            event.amountLeft,
            name(event.card),
            category = event.category,
            more = listOfNotNull(
                resources.getQuantityString(R.plurals.months_left, event.monthsLeft, event.monthsLeft),
                installmentEnd(event.endedOn),
            ).joinToString(", "),
        )
        is Event.Refund ->
            say(R.string.type_refund, event.amount, name(event.to), Way.IN, event.category)
        is Event.Borrow ->
            say(R.string.kind_borrow, event.amount, move(event.lender, event.to), Way.IN)
        is Event.Repay -> say(
            R.string.kind_repay,
            Math.addExact(event.principal, event.interest),
            move(event.from, event.lender),
            Way.OUT,
            more = if (event.interest > 0) text(R.string.detail_interest, formatPesos(event.interest)) else null,
        )
        is Event.Lend ->
            say(R.string.kind_lend, event.amount, move(event.from, event.borrower), Way.OUT)
        is Event.Collect ->
            say(R.string.kind_collect, event.amount, move(event.borrower, event.to), Way.IN)
        is Event.GiveUpLoan ->
            say(R.string.kind_give_up, event.amount, name(event.borrower), Way.OUT, event.category)
        is Event.CardPurchaseForSomeone ->
            say(R.string.kind_card_for_someone, event.amount, move(event.card, event.borrower))
        is Event.BalanceCorrection -> say(
            R.string.kind_correction,
            Math.abs(event.change),
            name(event.account),
            if (event.change < 0) Way.OUT else Way.IN,
            heading = name(
                if (event.change < 0) SystemAccounts.UNTRACKED_SPENDING else SystemAccounts.CORRECTION,
            ),
        )
        is Event.OpeningBalance -> say(
            R.string.kind_opening_balance,
            Math.abs(event.amount),
            name(event.account),
            more = if (event.account.kind.isDebt) text(R.string.detail_owed) else null,
        )
    }
}
