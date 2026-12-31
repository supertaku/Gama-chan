package com.supertaku.gamachan.plan

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.DateTile
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.Sheet
import com.supertaku.gamachan.ui.SheetAmount
import com.supertaku.gamachan.ui.SheetHead
import com.supertaku.gamachan.ui.SideAction
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.Gold
import com.supertaku.gamachan.ui.theme.OnGold

/** A bill that was paid, or pay that arrived: what was recorded for it, and a way to say that it did not happen. */
@Composable
fun PaidSheet(
    settled: Settled,
    book: Book,
    message: String?,
    onNotPaid: () -> Unit,
    /** Opens the entry itself, or the bill when there is none. */
    onEdit: () -> Unit,
    onClose: () -> Unit,
) {
    val today = currentDay()
    val pay = settled is Settled.Pay
    val name = when (settled) {
        is Settled.Pay -> stringResource(R.string.sweldo)
        is Settled.Bill -> settled.name
        is Settled.Already -> settled.item.name
    }
    val day = shortDay(settled.shownOn, today)
    val account = settled.entry?.moneyAccount(book).orEmpty()
    Sheet(
        title = name,
        tag = "screen_Paid",
        message = message,
        action = stringResource(if (pay) R.string.pay_not_arrived else R.string.bill_not_paid),
        onClose = onClose,
        onSave = onNotPaid,
        unsaved = false,
        canSave = true,
        foot = { SideAction(LiveIcons.Edit, stringResource(R.string.edit), "sheet_edit", onEdit) },
    ) {
        SheetHead(
            name,
            when (settled) {
                is Settled.Pay -> stringResource(R.string.pay_arrived_on, day, account)
                is Settled.Bill -> stringResource(R.string.bill_paid_on, day, account)
                is Settled.Already -> stringResource(R.string.bill_already_due, day)
            },
        ) {
            val item = when (settled) {
                is Settled.Pay -> null
                is Settled.Bill -> settled.item
                is Settled.Already -> settled.item
            }
            if (item != null) {
                CategoryTile(book.accounts.find { it.id == item.categoryId }?.look ?: CategoryLook.BILLS)
            } else {
                DateTile(settled.date, today, Gold, OnGold)
            }
        }
        SheetAmount(formatPesos(settled.amount), "", "paid_amount")
        Text(
            when (settled) {
                is Settled.Pay -> stringResource(R.string.pay_not_arrived_note, account)
                is Settled.Bill -> stringResource(R.string.bill_not_paid_note, account)
                is Settled.Already -> stringResource(R.string.bill_due_again_note)
            },
            Modifier.testTag("paid_note"),
            style = MaterialTheme.typography.bodySmall,
            color = softer(),
        )
    }
}

private fun Entry.moneyAccount(book: Book): String {
    val account = when (val event = transaction.event) {
        is Event.Income -> event.to
        is Event.Expense -> event.from
        is Event.CardPurchase -> event.card
        is Event.CardPayment -> event.from
        is Event.Repay -> event.from
        else -> null
    }
    return book.accounts.find { it.id == account?.id }?.name.orEmpty()
}
