package com.supertaku.gamachan.loans

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.supertaku.gamachan.R
import com.supertaku.gamachan.cards.InstallmentState
import com.supertaku.gamachan.cards.billParts
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.plan.nextCardDue
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.GrowBar
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.Movement
import com.supertaku.gamachan.ui.PersonTile
import com.supertaku.gamachan.ui.Sheet
import com.supertaku.gamachan.ui.SheetAmount
import com.supertaku.gamachan.ui.SheetHead
import com.supertaku.gamachan.ui.SheetList
import com.supertaku.gamachan.ui.SideAction
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.StartedWith
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.capitalized
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.IOweLook
import com.supertaku.gamachan.ui.theme.OwedToMeLook
import kotlin.math.abs

/**
 * Someone on a loan: what is left, how much of it is paid back, and what happened last. [onMoney] opens the sheet for
 * an amount, and [onPay] the one of the repayment that is planned next, when there is one.
 */
@Composable
fun PersonSheet(
    row: PersonLoan,
    book: Book,
    message: String?,
    onMoney: (EntryType) -> Unit,
    onPay: () -> Unit,
    /** Opens the form for when and how much of it is paid back. */
    onPlan: () -> Unit,
    onEdit: () -> Unit,
    /** Opens the entry a loan from before the app started with. */
    onStart: (Entry) -> Unit,
    onClose: () -> Unit,
) {
    val today = currentDay()
    val person = row.person
    val owed = person.kind == AccountKind.I_OWE
    val look = if (owed) IOweLook else OwedToMeLook
    val story = remember(book, person) { book.loanStory(person) }
    // Paid off, only a new loan is left to add. That is what the other button does already.
    val open = row.left > 0
    Sheet(
        title = person.name,
        tag = "screen_PersonSheet",
        message = message,
        action = stringResource(
            when {
                !open -> if (owed) R.string.person_borrow_from else R.string.person_lend_to
                owed -> R.string.person_pay
                else -> R.string.person_paid_me
            },
            person.name,
        ),
        onClose = onClose,
        onSave = {
            when {
                !open -> onMoney(if (owed) EntryType.BORROW else EntryType.LEND)
                !owed -> onMoney(EntryType.COLLECT)
                row.next != null -> onPay()
                else -> onMoney(EntryType.REPAY)
            }
        },
        unsaved = false,
        canSave = true,
        foot = {
            if (open) {
                SideAction(LiveIcons.More, stringResource(if (owed) R.string.person_borrow else R.string.person_lend), "person_more") {
                    onMoney(if (owed) EntryType.BORROW else EntryType.LEND)
                }
            }
            // Without it nothing of the loan is taken off safe to spend, so it is not kept under Edit.
            if (open && owed && row.plan == null) {
                SideAction(LiveIcons.Calendar, stringResource(R.string.person_plan), "person_plan_payments", onPlan)
            }
            SideAction(LiveIcons.Edit, stringResource(R.string.edit), "sheet_edit", onEdit)
        },
    ) {
        val overdue = row.next != null && row.next.date < today
        SheetHead(
            person.name,
            personNote(row, book, today),
            noteColor = if (overdue) MaterialTheme.colorScheme.error else softer(),
        ) { PersonTile(person) }
        SheetAmount(
            formatPesos(row.left),
            if (open) {
                stringResource(R.string.loan_paid_back, formatPesos(story.paid), formatPesos(story.lent))
            } else {
                ""
            },
            "loan_left",
        )
        if (open) GrowBar(story.part, look.color)
        SheetList(stringResource(R.string.last_movements), story.last.isNotEmpty(), "loan_moves") {
            story.last.forEach { move ->
                val money = move.money
                Movement(
                    stringResource(
                        R.string.what_and_when,
                        stringResource(move.word()),
                        shortDay(move.entry.transaction.date, today),
                    ),
                    // Plus only for money that came in and minus for money that went out.
                    if (money == 0L) formatPesos(abs(move.change)) else (if (money > 0) "+" else "") + formatPesos(money),
                )
            }
        }
        story.start?.let { start -> StartedWith(start) { onStart(start) } }
    }
}

private fun LoanMove.word(): Int = when (entry.transaction.event) {
    is Event.Borrow -> R.string.kind_borrow
    is Event.Repay -> R.string.kind_repay
    is Event.Lend -> R.string.kind_lend
    is Event.Collect -> R.string.move_paid_back
    is Event.GiveUpLoan -> R.string.kind_give_up
    is Event.CardPurchaseForSomeone -> R.string.move_card_for
    else -> R.string.kind_correction
}

/**
 * One installment: what is left of it, how far along it is, and the bill it is paid with. The button pays that whole
 * bill, as a card or pay later account takes one payment for all that is on it.
 */
@Composable
fun InstallmentSheet(
    row: InstallmentState,
    book: Book,
    message: String?,
    onPayBill: () -> Unit,
    onPayOff: () -> Unit,
    onEdit: () -> Unit,
    onClose: () -> Unit,
) {
    val today = currentDay()
    val category = row.category(book)
    val look = category?.look ?: CategoryLook.OTHER
    val name = row.title(category)
    val due = remember(book, today, row.card) { book.nextCardDue(row.card.id, today) }
    val parts = remember(book, today, due) {
        due?.let { book.billParts(row.card, it.item.amount, it.date, today) }.orEmpty()
    }
    var ending by rememberSaveable { mutableStateOf(false) }

    Sheet(
        title = name,
        tag = "screen_InstallmentSheet",
        message = message,
        action = if (due == null) {
            stringResource(R.string.installment_pay_card, row.card.name)
        } else {
            stringResource(R.string.installment_pay_bill, row.card.name, formatPesos(due.item.amount))
        },
        onClose = onClose,
        onSave = onPayBill,
        unsaved = false,
        canSave = true,
        foot = {
            SideAction(LiveIcons.Done, stringResource(R.string.installment_pay_off), "installment_pay_off") { ending = true }
            SideAction(LiveIcons.Edit, stringResource(R.string.edit), "sheet_edit", onEdit)
        },
    ) {
        SheetHead(name, stringResource(R.string.installment_each, formatPesos(row.share), row.card.name)) { CategoryTile(look) }
        SheetAmount(
            formatPesos(row.left.amount),
            stringResource(
                R.string.left_and_paid,
                pluralStringResource(R.plurals.paid_of, row.count, row.paid, row.count),
            ),
            "installment_left",
        )
        GrowBar(row.paid.toFloat() / row.count, look.color)
        if (due != null) {
            SheetList(
                stringResource(R.string.bill_of, row.card.name, shortDay(due.date, today)),
                any = true,
                tag = "installment_bill",
            ) {
                parts.forEach { part ->
                    val entry = part.entry
                    val what = when {
                        entry == null -> stringResource(R.string.bill_rest)
                        entry.note.isNotBlank() -> entry.note.capitalized()
                        else -> (entry.transaction.event as Event.Installment).category.id
                            .let { id -> book.accounts.find { it.id == id }?.name.orEmpty() }
                    }
                    Movement(what, formatPesos(part.amount))
                }
                Movement(stringResource(R.string.bill_all), formatPesos(due.item.amount))
            }
        }
    }

    if (ending) {
        AlertDialog(
            onDismissRequest = { ending = false },
            title = { Text(stringResource(R.string.pay_off_title)) },
            text = { Text(stringResource(R.string.pay_off_text, formatPesos(row.left.amount), row.card.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        ending = false
                        onPayOff()
                    },
                    modifier = Modifier.testTag("confirm_pay_off"),
                ) { Text(stringResource(R.string.installment_pay_off)) }
            },
            dismissButton = {
                TextButton({ ending = false }, sound = Sound.CLOSE) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
