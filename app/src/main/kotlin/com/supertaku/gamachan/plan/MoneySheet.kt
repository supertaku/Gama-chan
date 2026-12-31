package com.supertaku.gamachan.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.entry.AccountChoice
import com.supertaku.gamachan.entry.AmountField
import com.supertaku.gamachan.entry.CorrectionOffer
import com.supertaku.gamachan.entry.DateField
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.PaymentsFields
import com.supertaku.gamachan.entry.ShortageNote
import com.supertaku.gamachan.entry.accountLabel
import com.supertaku.gamachan.loans.left
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.BankTile
import com.supertaku.gamachan.ui.BigAmount
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.Movement
import com.supertaku.gamachan.ui.PersonTile
import com.supertaku.gamachan.ui.Sheet
import com.supertaku.gamachan.ui.SheetHead
import com.supertaku.gamachan.ui.SheetList
import com.supertaku.gamachan.ui.SideAction
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.TapText
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.formatTypedPesos
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.CategoryLook
import java.time.LocalDate

/**
 * Money going to a bill, a card or a person, or coming back from one. The amount is large and can be typed over, and
 * the account and the day are one small line. What is changed here is for this one time: [onEdit] is for the thing
 * itself.
 */
@Composable
fun MoneySheet(
    form: Form.Money,
    book: Book,
    message: String?,
    onChange: (Form.Money) -> Unit,
    onSave: () -> Unit,
    onSkip: () -> Unit,
    /** It was paid in advance or by someone else, so no money leaves an account for it. */
    onAlready: () -> Unit,
    /** Sets money aside for the bill instead of paying it. */
    onSetAside: () -> Unit,
    /** Frees the money set aside for it. */
    onFree: () -> Unit,
    /** Keeps what the bill says, in place of the estimate, without paying it. */
    onAmount: (Long) -> Unit,
    onEdit: () -> Unit,
    onClose: () -> Unit,
) {
    val draft = form.draft
    val today = currentDay()
    val accounts = book.accounts
    val saved = book.plans.planned.find { it.id == form.bill?.plannedId }
    val item = form.bill?.let { saved?.on(it.due) }
    val card = accounts.find { it.id == draft.toId && it.kind.isCard }
    val person = draft.personRow(accounts)
    val due = form.due?.let(LocalDate::ofEpochDay)
    val late = due != null && due < today
    var skipping by rememberSaveable { mutableStateOf(false) }
    var already by rememberSaveable { mutableStateOf(false) }
    fun change(next: EntryDraft) = onChange(form.copy(draft = next))

    val who = draft.personName(accounts)
    val name = when (draft.type) {
        EntryType.COLLECT -> stringResource(R.string.person_paid_me, who)
        EntryType.REPAY -> stringResource(R.string.person_pay, who)
        EntryType.LEND, EntryType.CARD_FOR -> stringResource(R.string.person_lend_to, who)
        EntryType.BORROW -> stringResource(R.string.person_borrow_from, who)
        else -> card?.name ?: item?.name.orEmpty()
    }
    val left = person?.let { book.left(it) }
    val aside = remember(book, form.bill, item) {
        val bill = form.bill ?: return@remember null
        item?.let { book.setAsideFor(BillDue(bill.plannedId, bill.due)).aside(it.amount) }
    }
    val notes = listOfNotNull(
        due?.let { dueWords(it, today) },
        if (item != null && aside != null) asideText(book, item, aside) else null,
        item?.let { paidOf(book, it) },
        left?.takeIf { it > 0 && due == null }?.let { stringResource(R.string.amount_left, formatPesos(it)) },
    )
    val cents = parseCentavos(draft.amount)
    val named = draft.accountOptions(accounts).any { it.id == draft.accountId }
    Sheet(
        title = name,
        tag = "screen_Money",
        message = message,
        action = stringResource(if (due != null) R.string.bill_paid_title else R.string.save),
        onClose = onClose,
        onSave = onSave,
        unsaved = draft != form.start,
        canSave = cents != null && cents > 0 && named && !draft.paymentsMissing(accounts),
        foot = when {
            // A card's payment comes from the card itself, so there is nothing to pass over.
            card != null -> ({ SideAction(LiveIcons.Edit, stringResource(R.string.edit), "sheet_edit", onEdit) })
            item != null -> ({
                if (aside?.full == true) {
                    SideAction(LiveIcons.TakeBack, stringResource(R.string.bill_unready), "bill_free", onFree)
                } else if (book.takesMoney(item)) {
                    SideAction(LiveIcons.Accounts, stringResource(R.string.bill_ready), "bill_set_aside", onSetAside)
                }
                if (item.cardId == null && item.lenderId == null) {
                    SideAction(LiveIcons.Done, stringResource(R.string.bill_already), "bill_already") { already = true }
                }
                SideAction(LiveIcons.Skip, stringResource(R.string.skip), "sheet_skip") { skipping = true }
                SideAction(LiveIcons.Edit, stringResource(R.string.edit), "sheet_edit", onEdit)
            })
            else -> null
        },
    ) {
        SheetHead(
            name,
            notes.joinToString(" · "),
            noteColor = if (late) MaterialTheme.colorScheme.error else softer(),
        ) {
            if (card != null) {
                BankTile(card)
            } else if (person != null) {
                PersonTile(person)
            } else {
                CategoryTile(accounts.find { it.id == draft.categoryId }?.look ?: CategoryLook.OTHER)
            }
        }
        BigAmount(draft.amount, { change(draft.copy(amount = it)) }, "amount", focus = form.start.amount.isBlank())
        if (saved?.estimated == true) {
            // The bill came, and is paid another day: what it says is worth knowing now.
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(if (item?.estimated == true) R.string.bill_estimate_note else R.string.bill_actual_note),
                    Modifier.testTag("bill_estimate"),
                    style = MaterialTheme.typography.bodySmall,
                    color = softer(),
                )
                if (cents != null && cents > 0 && cents != item?.amount) {
                    TextButton({ onAmount(cents) }, Modifier.heightIn(min = 48.dp).testTag("bill_amount_save")) {
                        Text(stringResource(R.string.bill_amount_save))
                    }
                }
            }
        }
        WhereAndWhen(draft, book, onChange = ::change)
        ShortageNote(book, draft, paying = form.bill?.let { BillDue(it.plannedId, it.due) })
        if (draft.type == EntryType.REPAY && left != null && cents != null && cents > left) {
            Text(
                stringResource(R.string.left_repay, formatPesos(left)),
                style = MaterialTheme.typography.bodySmall,
                color = softer(),
                modifier = Modifier.testTag("left_hint"),
            )
        }
        CorrectionOffer(draft, book, ::change)
        val last = when {
            card != null -> book.lastCardPayments(card.id)
            item != null -> book.lastPayments(item)
            else -> emptyList()
        }
        SheetList(stringResource(R.string.last_payments), last.isNotEmpty(), "last_payments") {
            last.forEach { Movement(shortDay(it.transaction.date, today), formatPesos(-it.paid())) }
        }
    }

    if (already && due != null) {
        AlertDialog(
            onDismissRequest = { already = false },
            title = { Text(stringResource(R.string.bill_already_title)) },
            text = { Text(stringResource(R.string.bill_already_text, shortDay(due, today))) },
            confirmButton = {
                TextButton(
                    onClick = {
                        already = false
                        onAlready()
                    },
                    modifier = Modifier.testTag("confirm_already"),
                ) { Text(stringResource(R.string.bill_already)) }
            },
            dismissButton = {
                TextButton({ already = false }, sound = Sound.CLOSE) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    if (skipping) {
        AlertDialog(
            onDismissRequest = { skipping = false },
            title = { Text(stringResource(R.string.skip_title)) },
            text = { Text(stringResource(R.string.skip_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        skipping = false
                        onSkip()
                    },
                    modifier = Modifier.testTag("confirm_skip"),
                ) { Text(stringResource(R.string.skip)) }
            },
            dismissButton = {
                TextButton({ skipping = false }, sound = Sound.CLOSE) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** "3 of 12 paid", or null for one that has no last payment. */
@Composable
internal fun paidOf(book: Book, item: PlannedRow): String? = item.payments?.let {
    val all = it + item.paidBefore
    pluralStringResource(R.plurals.paid_of, all, book.paymentsMade(item) + item.paidBefore, all)
}

/** "Due today", "Overdue since Jan 8", "Due Jan 8". */
@Composable
internal fun dueWords(date: LocalDate, today: LocalDate): String = when {
    date < today -> stringResource(R.string.due_since, shortDay(date, today))
    date == today -> stringResource(R.string.due_today)
    else -> stringResource(R.string.due_on, shortDay(date, today))
}

/**
 * "From BDO, today", in one line. A tap opens the fields for both. They are open already when there is no account yet,
 * as it is never filled in quietly.
 */
@Composable
internal fun WhereAndWhen(
    draft: EntryDraft,
    book: Book,
    /** False when the account is settled, so that only the day can be changed. */
    asksAccount: Boolean = true,
    onChange: (EntryDraft) -> Unit,
) {
    val accounts = book.accounts
    val today = currentDay()
    val account = accounts.find { it.id == draft.accountId }
    var open by rememberSaveable { mutableStateOf(account == null) }
    val into = draft.type == EntryType.INCOME || draft.type == EntryType.COLLECT || draft.type == EntryType.BORROW
    val date = LocalDate.ofEpochDay(draft.date)
    val day = if (date == today) stringResource(R.string.today_small) else shortDay(date, today)
    val extra = parseCentavos(draft.interest)?.takeIf { it > 0 && draft.type == EntryType.REPAY }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TapText(
            if (account == null) {
                stringResource(R.string.where_none)
            } else {
                stringResource(if (into) R.string.where_into else R.string.where_from, account.name, day)
            },
            { open = !open },
            Modifier.testTag("where"),
            color = if (account == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        if (extra != null && !open) {
            Text(
                stringResource(R.string.interest_in_it, formatTypedPesos(extra)),
                style = MaterialTheme.typography.bodySmall,
                color = softer(),
            )
        }
        if (open) {
            if (asksAccount) {
                AccountChoice(
                    label = accountLabel(draft.type),
                    options = draft.accountOptions(accounts),
                    selected = draft.accountId,
                    tag = "account",
                    onPick = { onChange(draft.withAccount(it, accounts)) },
                )
            }
            DateField(date) { onChange(draft.copy(date = it.toEpochDay())) }
            if (draft.type == EntryType.REPAY) {
                AmountField(draft.interest, R.string.field_interest, "interest", Spot.INTEREST) { onChange(draft.copy(interest = it)) }
            }
        }
        if (draft.paymentsMissing(accounts)) PaymentsFields(draft, accounts, onChange)
    }
}
