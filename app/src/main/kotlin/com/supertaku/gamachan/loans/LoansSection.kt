package com.supertaku.gamachan.loans

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.mascot.Clip
import com.supertaku.gamachan.mascot.EmptyNote
import com.supertaku.gamachan.plan.Due
import com.supertaku.gamachan.ui.Action
import com.supertaku.gamachan.ui.Actions
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.LetterTile
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.plainAmount
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.IOweLook
import com.supertaku.gamachan.ui.theme.OwedToMeLook
import java.time.LocalDate

/**
 * The Loans part of the Plan tab: who I owe and who owes me, with what is left. [onEntry] opens the entry
 * form, [onDue] pays a planned repayment, [onPlan] and [onChangePlan] open the planned item's form, and
 * [onRename] the one for a person's name.
 */
@Composable
fun LoansList(
    book: Book,
    onEntry: (EntryDraft) -> Unit,
    onDue: (Due) -> Unit,
    onPlan: (Long) -> Unit,
    onChangePlan: (Long) -> Unit,
    onRename: (AccountRow) -> Unit,
) {
    val today = LocalDate.now()
    val loans = remember(book, today) { book.loans(today) }
    var person by rememberSaveable { mutableStateOf<Long?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }

    if (loans.isEmpty) {
        EmptyNote(book, stringResource(R.string.loans_empty), Clip.COMFORTABLE, "loans_empty")
    }
    if (loans.iOwe.isNotEmpty()) {
        FloatingCard(Modifier.rise(0)) {
            CardHeading(stringResource(R.string.loans_i_owe), formatPesos(loans.iOweTotal), "total_i_owe")
            loans.iOwe.forEach { row -> PersonRow(row, today) { person = row.person.id } }
        }
    }
    if (loans.owedToMe.isNotEmpty()) {
        FloatingCard(Modifier.rise(1)) {
            CardHeading(stringResource(R.string.loans_owed_to_me), formatPesos(loans.owedToMeTotal), "total_owed_to_me")
            loans.owedToMe.forEach { row -> PersonRow(row, today) { person = row.person.id } }
        }
    }
    WideButton(stringResource(R.string.loans_add), { adding = true }, Modifier.rise(2).testTag("add_loan"))

    fun entry(type: EntryType, personId: Long? = null, amount: String = "") {
        adding = false
        person = null
        // A loan from before is dated the day records started, so that payments since then fit after it.
        val before = type == EntryType.OWED_BY_ME || type == EntryType.OWED_TO_ME
        val date = if (before) book.settings.recordsSince ?: today else today
        onEntry(EntryDraft(date = date.toEpochDay(), type = type, amount = amount, personId = personId))
    }
    val hasCard = book.accounts.any { it.kind == AccountKind.CREDIT_CARD }

    if (adding) {
        Actions(stringResource(R.string.loans_add), onDismiss = { adding = false }) {
            Action(stringResource(R.string.add_borrowed), "add_borrowed") { entry(EntryType.BORROW) }
            Action(stringResource(R.string.add_lent), "add_lent") { entry(EntryType.LEND) }
            if (hasCard) Action(stringResource(R.string.add_card_for), "add_card_for") { entry(EntryType.CARD_FOR) }
            Action(stringResource(R.string.add_owed_by_me), "add_owed_by_me") { entry(EntryType.OWED_BY_ME) }
            Action(stringResource(R.string.add_owed_to_me), "add_owed_to_me") { entry(EntryType.OWED_TO_ME) }
        }
    }

    // Gone once nothing is left and nothing is planned.
    val open = (loans.iOwe + loans.owedToMe).find { it.person.id == person }
    if (open != null) {
        val id = open.person.id
        Actions(open.person.name, onDismiss = { person = null }) {
            if (open.person.kind == AccountKind.I_OWE) {
                val next = open.next
                if (next != null) {
                    Action(stringResource(R.string.person_pay_due, shortDay(next.date, today)), "person_pay_due") {
                        person = null
                        onDue(next)
                    }
                }
                if (open.left > 0) {
                    Action(stringResource(R.string.person_repay), "person_repay") { entry(EntryType.REPAY, id) }
                }
                Action(stringResource(R.string.person_borrow), "person_borrow") { entry(EntryType.BORROW, id) }
                val plan = open.plan
                if (plan != null) {
                    Action(stringResource(R.string.person_change_plan), "person_change_plan") {
                        person = null
                        onChangePlan(plan.id)
                    }
                } else {
                    Action(stringResource(R.string.person_plan), "person_plan") {
                        person = null
                        onPlan(id)
                    }
                }
            } else {
                Action(stringResource(R.string.person_collect), "person_collect") { entry(EntryType.COLLECT, id) }
                Action(stringResource(R.string.person_lend), "person_lend") { entry(EntryType.LEND, id) }
                if (hasCard) {
                    Action(stringResource(R.string.person_card), "person_card") { entry(EntryType.CARD_FOR, id) }
                }
                Action(stringResource(R.string.person_give_up), "person_give_up") {
                    entry(EntryType.GIVE_UP, id, plainAmount(open.left))
                }
            }
            Action(stringResource(R.string.person_rename), "person_rename") {
                person = null
                onRename(open.person)
            }
        }
    }
}

@Composable
private fun PersonRow(row: PersonLoan, today: LocalDate, onClick: () -> Unit) {
    val next = row.next
    val overdue = next != null && next.date < today
    val note = when {
        row.person.kind == AccountKind.OWES_ME -> stringResource(R.string.loans_not_counted)
        row.left <= 0 -> stringResource(R.string.loans_paid_off)
        next == null -> ""
        else -> stringResource(
            if (overdue) R.string.loans_overdue else R.string.loans_next,
            formatPesos(next.item.amount),
            shortDay(next.date, today),
        )
    }
    ItemRow(
        name = row.person.name,
        note = note,
        amount = formatPesos(row.left),
        onClick = onClick,
        modifier = Modifier.testTag("loan_row_${row.person.id}"),
        noteColor = if (overdue) MaterialTheme.colorScheme.error else softer(),
    ) { CategoryTile(if (row.person.kind == AccountKind.I_OWE) IOweLook else OwedToMeLook) }
}
