package com.supertaku.gamachan.plan

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.mascot.Clip
import com.supertaku.gamachan.mascot.EmptyNote
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.DateTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.HeadingAdd
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.onTile
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.tile
import java.time.LocalDate

/** Bills that are over and still listed. Older ones are in the calendar on the day they were paid. */
private const val MOST_DONE = 5

/**
 * The Bills part of the Plan tab: each one with its next due date and whether its money is set aside, and where.
 * [onDue] opens the sheet of that date, and [onChange] the form of a bill that is over.
 */
@Composable
fun BillsList(book: Book, onAdd: () -> Unit, onDue: (Due) -> Unit, onChange: (Long) -> Unit) {
    val today = currentDay()
    val bills = remember(book, today) { book.bills(today) }
    val payday = remember(book, today) { book.paydays().next(book.ledger, today)?.date }
    val (open, done) = bills.partition { it.next != null }
    val (soon, later) = open.partition { payday == null || checkNotNull(it.next).date < payday }
    val add = HeadingAdd(stringResource(R.string.add_bill), "add_bill", onAdd)

    if (open.isEmpty()) EmptyNote(book, stringResource(R.string.bills_empty), Clip.LOOK_AROUND, "bills_empty")

    @Composable
    fun Group(title: Int, rows: List<BillState>, turn: Int, add: HeadingAdd?) {
        if (rows.isEmpty()) return
        FloatingCard(Modifier.rise(turn)) {
            CardHeading(stringResource(title), add = add)
            rows.forEach { bill -> BillRow(bill, book, today) { onDue(checkNotNull(bill.next)) } }
        }
    }
    Group(if (payday == null) R.string.coming_up else R.string.before_payday, soon, 0, add)
    Group(R.string.after_payday, later, 1, add.takeIf { soon.isEmpty() })
    if (done.isNotEmpty()) {
        FloatingCard(Modifier.rise(2)) {
            CardHeading(stringResource(R.string.bills_done))
            done.sortedByDescending { it.item.id }.take(MOST_DONE).forEach { bill ->
                ItemRow(
                    name = bill.item.name,
                    note = "",
                    amount = formatPesos(-bill.item.amount),
                    onClick = { onChange(bill.item.id) },
                    modifier = Modifier.testTag("bill_${bill.item.id}"),
                ) { CategoryTile(book.lookOf(bill)) }
            }
        }
    }
    if (open.isEmpty()) WideButton(add.name, onAdd, Modifier.rise(3).testTag("add_bill"))
}

private fun Book.lookOf(bill: BillState): CategoryLook =
    accounts.find { it.id == bill.item.categoryId }?.look ?: CategoryLook.BILLS

@Composable
private fun BillRow(bill: BillState, book: Book, today: LocalDate, onClick: () -> Unit) {
    val due = checkNotNull(bill.next)
    val look = book.lookOf(bill)
    val late = due.date < today
    val kept = asideText(book, due.item, bill.aside)
    ItemRow(
        name = bill.item.name,
        note = listOfNotNull(
            if (due.date <= today) dueWords(due.date, today) else null,
            if (due.item.estimated) stringResource(R.string.bill_estimate) else null,
            kept,
        ).joinToString(" · "),
        amount = formatPesos(-bill.item.amount),
        onClick = onClick,
        modifier = Modifier.testTag("bill_${bill.item.id}"),
        noteColor = if (late) MaterialTheme.colorScheme.error else softer(),
    ) { DateTile(due.date, today, look.tile(), look.onTile()) }
}

/** The account that pays it, and whether the money is there: "Ready in BDO", "Paid from BDO, not ready yet". */
@Composable
internal fun asideText(book: Book, item: PlannedRow, aside: Aside): String? = when {
    // The bill of a card: the account its last payment came from.
    item.cardId != null && book.accounts.none { it.id == item.accountId } ->
        book.cardPaidFrom(item.cardId)?.let { stringResource(R.string.bill_paid_from, it.name) } ?: stringResource(R.string.no_account)
    book.accounts.none { it.id == item.accountId && !it.hidden } -> stringResource(R.string.no_account)
    // Its money was spent on something else since.
    aside.amount > 0 && aside.places.keys.any(book::lacksKept) ->
        stringResource(R.string.bill_short, book.accounts.first { it.id == aside.places.keys.first(book::lacksKept) }.name)
    aside.full -> stringResource(R.string.bill_kept, book.placesOf(aside))
    aside.amount > 0 -> stringResource(R.string.bill_partly_kept, formatPesos(aside.amount), book.placesOf(aside))
    book.takesMoney(item) -> stringResource(R.string.bill_not_kept, book.accounts.first { it.id == item.accountId }.name)
    item.cardId == null -> book.accounts.find { it.id == item.accountId }?.let { stringResource(R.string.bill_by_card, it.name) }
    else -> book.accounts.find { it.id == item.accountId }?.let { stringResource(R.string.bill_paid_from, it.name) }
}

/** The account the last payment of this card came from. */
private fun Book.cardPaidFrom(cardId: Long): AccountRow? = lastCardPayments(cardId)
    .firstNotNullOfOrNull { (it.transaction.event as? Event.CardPayment)?.from?.id }
    ?.let { id -> accounts.find { it.id == id && !it.hidden } }
