package com.supertaku.gamachan.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.entry.AccountChoice
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.BankTile
import com.supertaku.gamachan.ui.BigAmount
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.FieldLabel
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.PersonTile
import com.supertaku.gamachan.ui.Sheet
import com.supertaku.gamachan.ui.SheetHead
import com.supertaku.gamachan.ui.SideAction
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.CategoryLook
import java.time.LocalDate

/** Setting money aside for a bill: how much, where it is kept, and whether it has to be moved there first. */
@Composable
fun BillMoneySheet(
    form: Form.BillMoney,
    book: Book,
    message: String?,
    onChange: (Form.BillMoney) -> Unit,
    onSave: () -> Unit,
    /** Frees what was set aside for it before. */
    onFree: () -> Unit,
    onClose: () -> Unit,
) {
    val draft = form.draft
    val today = currentDay()
    val item = book.plans.planned.find { it.id == draft.bill.plannedId }?.on(draft.bill.due) ?: return
    val aside = remember(book, draft.bill) { book.setAsideFor(draft.bill).aside(item.amount) }
    val accounts = book.accounts.filter { it.kind.isMoney && !it.hidden }
    val others = accounts.filter { it.id != draft.accountId }
    fun change(next: BillMoneyDraft) = onChange(form.copy(draft = next))

    val person = book.accounts.find { it.id == item.lenderId }
    val title = stringResource(R.string.bill_ready_for, person?.name ?: item.name)
    val cents = parseCentavos(draft.amount)
    val problem = remember(book, draft) { book.problemOf(draft) }
    Sheet(
        title = title,
        tag = "screen_BillMoney",
        message = message,
        action = stringResource(R.string.bill_ready),
        onClose = onClose,
        onSave = onSave,
        unsaved = draft != form.start,
        canSave = cents != null && cents > 0 && draft.accountId != null && problem == null,
        foot = if (aside.amount > 0) {
            { SideAction(LiveIcons.TakeBack, stringResource(R.string.bill_unready), "bill_free", onFree) }
        } else {
            null
        },
    ) {
        val due = LocalDate.ofEpochDay(draft.bill.due)
        SheetHead(
            title,
            listOfNotNull(
                dueWords(due, today),
                asideText(book, item, aside).takeIf { aside.amount > 0 },
            ).joinToString(" · "),
        ) {
            if (person != null) {
                PersonTile(person)
            } else {
                CategoryTile(book.accounts.find { it.id == item.categoryId }?.look ?: CategoryLook.BILLS)
            }
        }
        BigAmount(draft.amount, { change(draft.copy(amount = it)) }, "bill_amount")
        // It is kept in the account the bill is paid from, which is changed with the bill. Only a bill without one asks.
        val known = accounts.find { it.id == form.start.accountId }
        if (known != null) {
            KeptIn(known)
        } else {
            AccountChoice(
                label = R.string.goal_account,
                options = accounts,
                selected = draft.accountId,
                tag = "account",
                onPick = { change(draft.copy(accountId = it, from = draft.from.takeIf { from -> from != it })) },
            )
        }
        if (draft.accountId != null && others.isNotEmpty()) {
            val there = stringResource(R.string.bill_there_already)
            Choice(
                label = stringResource(R.string.bill_move_from),
                options = listOf(null) + others,
                selected = others.find { it.id == draft.from },
                name = { it?.name ?: there },
                tag = { "from_${it?.id ?: "none"}" },
                onPick = { change(draft.copy(from = it?.id)) },
            )
        }
        if (problem != null) {
            Text(
                problem,
                Modifier.testTag("bill_not_free"),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (problem == null) safeChange(book, draft, today)?.let {
                Text(it, Modifier.testTag("bill_safe_after"), style = MaterialTheme.typography.titleSmall)
            }
            Text(stringResource(R.string.bill_keep_note), style = MaterialTheme.typography.bodySmall, color = softer())
        }
    }
}

/** The account the money is kept in, only to be read. */
@Composable
private fun KeptIn(account: AccountRow) {
    Column(Modifier.testTag("bill_account").semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(R.string.goal_account))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            BankTile(account)
            Text(account.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** What it does to safe to spend, and why when that is nothing. */
@Composable
private fun safeChange(book: Book, draft: BillMoneyDraft, today: LocalDate): String? {
    val before = remember(book, today) { book.ledger.safeToSpend(book.budget(today), today) }
    val after = remember(book, draft, today) { book.safeAfter(draft, today) }
    val counted = book.accounts.any { it.forSpending && (it.id == draft.accountId || it.id == draft.from) }
    return when (after) {
        null, SafeToSpend.NoPayday -> null
        before -> stringResource(if (counted) R.string.safe_stays_taken else R.string.safe_stays_elsewhere)
        is SafeToSpend.Enough -> stringResource(R.string.safe_after, formatPesos(after.amount))
        is SafeToSpend.Short -> noneAfter(book.toReady(after))
    }
}

/** Said in place of an amount when nothing is safe to spend after a change, with what is [toReady] for what is due. */
@Composable
internal fun noneAfter(toReady: Long): String = if (toReady > 0) {
    stringResource(R.string.safe_after_ready, formatPesos(0), formatPesos(toReady))
} else {
    stringResource(R.string.safe_after, formatPesos(0))
}
