package com.supertaku.gamachan.history

import androidx.annotation.StringRes
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import java.io.Serializable
import java.time.YearMonth

/** The groups History can be narrowed to. */
enum class TypeGroup(@StringRes val label: Int) {
    EXPENSE(R.string.type_expense),
    INCOME(R.string.type_income),
    TRANSFER(R.string.type_transfer),
    REFUND(R.string.type_refund),
    UTANG(R.string.group_utang),
    ADJUSTMENT(R.string.group_adjustment),
}

fun Event.group(): TypeGroup = when (this) {
    // A loan that was already running belongs with the loans.
    is Event.OpeningBalance ->
        if (account.kind == AccountKind.OWES_ME || account.kind == AccountKind.I_OWE) {
            TypeGroup.UTANG
        } else {
            TypeGroup.ADJUSTMENT
        }
    is Event.Expense, is Event.CardPurchase, is Event.CardCharge, is Event.InstallmentPurchase -> TypeGroup.EXPENSE
    is Event.Income -> TypeGroup.INCOME
    is Event.Transfer, is Event.CardPayment -> TypeGroup.TRANSFER
    is Event.Refund -> TypeGroup.REFUND
    is Event.Borrow, is Event.Repay, is Event.Lend, is Event.Collect, is Event.GiveUpLoan,
    is Event.CardPurchaseForSomeone,
    -> TypeGroup.UTANG
    is Event.RunningInstallment, is Event.BalanceCorrection -> TypeGroup.ADJUSTMENT
}

/** What History is showing. Null means all. */
data class HistoryFilter(
    val query: String = "",
    val accountId: Long? = null,
    val categoryId: Long? = null,
    val type: TypeGroup? = null,
    /** Like "2027-01". */
    val month: String? = null,
) : Serializable {

    val isEmpty: Boolean get() = this == HistoryFilter()

    /** [names] comes from [accountNames]. Search looks in the note and in category and account names. */
    fun matches(entry: Entry, names: Map<Long, String>): Boolean {
        val event = entry.transaction.event
        val named = event.named()
        if (accountId != null && named.none { it.id == accountId }) return false
        if (categoryId != null && named.none { it.id == categoryId }) return false
        if (type != null && event.group() != type) return false
        if (month != null && YearMonth.from(entry.transaction.date).toString() != month) return false
        val wanted = query.trim()
        return wanted.isEmpty() ||
            (listOf(entry.note) + named.map { names[it.id].orEmpty() })
                .any { it.contains(wanted, ignoreCase = true) }
    }
}

/** What to list: the matching entries, newest day first and newest entry first within a day. */
fun history(entries: List<Entry>, filter: HistoryFilter, names: Map<Long, String>): List<Entry> = entries
    .filter { filter.matches(it, names) }
    .sortedWith(compareByDescending<Entry> { it.transaction.date }.thenByDescending { it.transaction.id })
