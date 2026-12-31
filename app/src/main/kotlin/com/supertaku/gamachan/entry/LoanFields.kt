package com.supertaku.gamachan.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.loans.knownPeople
import com.supertaku.gamachan.loans.left
import com.supertaku.gamachan.loans.loans
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.FieldLabel
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.PersonTile
import com.supertaku.gamachan.ui.SwitchRow
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.spot
import com.supertaku.gamachan.ui.troubled
import java.time.LocalDate

/**
 * What happened with a loan. [LOAN][EntryType.LOAN] itself is none of them, so nothing is picked for it. Paying
 * for someone with a card is lending too.
 */
@Composable
internal fun LoanChoice(draft: EntryDraft, accounts: List<AccountRow>, onChange: (EntryDraft) -> Unit) {
    val names = EntryType.LOANS.associateWith { stringResource(it.label) }
    Choice(
        label = stringResource(R.string.loan_what),
        options = EntryType.LOANS,
        selected = if (draft.type.lends) EntryType.LEND else draft.type.takeIf { it != EntryType.LOAN },
        name = { names.getValue(it) },
        tag = { "loan_${it.name}" },
        spot = Spot.LOAN,
        onPick = { onChange(draft.withType(it, accounts)) },
    )
}

/** The people there are loans with, to open one, or someone new. */
@Composable
internal fun LoanPeople(book: Book, onPerson: (AccountRow) -> Unit, onNew: () -> Unit) {
    val today = currentDay()
    val loans = remember(book, today) { book.loans(today) }
    if (loans.isEmpty) {
        Text(
            stringResource(R.string.loan_none_yet),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("loan_none"),
        )
    } else {
        FieldLabel(stringResource(R.string.loan_with))
        Column {
            (loans.iOwe + loans.owedToMe).forEach { row ->
                val owed = row.person.kind == AccountKind.I_OWE
                ItemRow(
                    name = row.person.name,
                    note = stringResource(if (owed) R.string.loans_i_owe else R.string.loan_owes_me),
                    amount = formatPesos(row.left),
                    onClick = { onPerson(row.person) },
                    modifier = Modifier.testTag("loan_person_${row.person.id}"),
                ) { PersonTile(row.person) }
            }
        }
    }
    WideButton(stringResource(R.string.loan_someone_new), onNew, Modifier.testTag("loan_new"))
}

/** A new loan: lent or borrowed, with whom, how much and from where, or one from before the app was used. */
@Composable
internal fun LoanForm(draft: EntryDraft, book: Book, onChange: (EntryDraft) -> Unit) {
    val accounts = book.accounts
    val before = draft.type == EntryType.OWED_BY_ME || draft.type == EntryType.OWED_TO_ME
    val borrowed = draft.type == EntryType.BORROW || draft.type == EntryType.OWED_BY_ME
    val chosen = draft.type != EntryType.LOAN
    val lent = stringResource(R.string.add_lent)
    val owing = stringResource(R.string.add_borrowed)

    // A loan from before is dated the day records started, so that payments since then fit after it.
    fun say(borrowed: Boolean, before: Boolean) {
        val type = when {
            before -> if (borrowed) EntryType.OWED_BY_ME else EntryType.OWED_TO_ME
            else -> if (borrowed) EntryType.BORROW else EntryType.LEND
        }
        val today = LocalDate.now()
        val was = draft.type == EntryType.OWED_BY_ME || draft.type == EntryType.OWED_TO_ME
        val date = when {
            before == was -> draft.date
            before -> (book.settings.recordsSince ?: today).toEpochDay()
            else -> today.toEpochDay()
        }
        onChange(draft.withType(type, accounts).copy(date = date))
    }

    Choice(
        label = null,
        options = listOf(false, true),
        selected = borrowed.takeIf { chosen },
        name = { if (it) owing else lent },
        tag = { if (it) "loan_BORROW" else "loan_LEND" },
        spot = Spot.LOAN,
        onPick = { say(it, before) },
    )
    AmountField(draft.amount, if (before) R.string.field_opening_owed else R.string.field_amount, "amount") {
        onChange(draft.copy(amount = it))
    }
    PersonField(draft, book, onChange)
    if (chosen && !before) {
        AccountChoice(
            label = accountLabel(draft.type),
            options = draft.accountOptions(accounts),
            selected = draft.accountId,
            tag = "account",
            onPick = { onChange(draft.withAccount(it, accounts)) },
        )
    }
    if (chosen) {
        SwitchRow(
            title = stringResource(if (borrowed) R.string.before_app_borrowed else R.string.before_app_lent),
            note = null,
            checked = before,
            onChange = { say(borrowed, it) },
            modifier = Modifier.testTag("before_app"),
        )
    }
    DateField(LocalDate.ofEpochDay(draft.date)) { onChange(draft.copy(date = it.toEpochDay())) }
    NoteField(draft, onChange)
}

/**
 * Who the loan is with: one already on a loan, or for a new loan a new name. For a repayment or a
 * collection only those with something left are offered. With [fixed] it cannot be changed, as when
 * paying a planned repayment.
 */
@Composable
internal fun PersonField(draft: EntryDraft, book: Book, onChange: (EntryDraft) -> Unit, fixed: Boolean = false) {
    val accounts = book.accounts
    val name = draft.personName(accounts)
    val row = draft.personRow(accounts)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (fixed) {
            Text(stringResource(R.string.field_who) + ": " + name, Modifier.testTag("person_fixed"))
        } else {
            val known = book.knownPeople().filter {
                draft.type.addsPerson || it.kind == draft.type.person && book.left(it, without = draft.id) > 0
            }
            // One chip to a name, preferably the one on this side of a loan. The one picked is always there.
            val chips = (listOfNotNull(row) + known.sortedBy { it.kind != draft.type.person })
                .distinctBy { it.name.trim().lowercase() }
                .sortedBy { it.name.lowercase() }
            if (chips.isNotEmpty()) {
                Choice(
                    label = stringResource(R.string.field_who),
                    options = chips,
                    selected = chips.find { draft.newName.isBlank() && it.name.trim().equals(name, ignoreCase = true) },
                    name = { it.name },
                    tag = { "person_${it.id}" },
                    spot = Spot.PERSON.takeUnless { draft.type.addsPerson },
                    onPick = { onChange(draft.copy(personId = it.id, newName = "")) },
                )
            } else if (!draft.type.addsPerson) {
                Text(stringResource(R.string.who_none), Modifier.testTag("who_none"))
            }
            if (draft.type.addsPerson) {
                OutlinedTextField(
                    value = draft.newName,
                    onValueChange = { onChange(draft.copy(newName = it.take(40), personId = null)) },
                    label = { Text(stringResource(R.string.field_new_person)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                    isError = troubled(Spot.PERSON),
                    modifier = Modifier.spot(Spot.PERSON).fillMaxWidth().testTag("new_person"),
                )
            }
        }
        val owing = draft.type == EntryType.REPAY || draft.type == EntryType.COLLECT ||
            draft.type == EntryType.GIVE_UP
        if (owing && row != null) {
            val left = formatPesos(maxOf(0L, book.left(row, without = draft.id)))
            val line = if (draft.type == EntryType.REPAY) R.string.left_repay else R.string.left_line
            Text(
                stringResource(line, left),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("left_hint"),
            )
        }
    }
}
