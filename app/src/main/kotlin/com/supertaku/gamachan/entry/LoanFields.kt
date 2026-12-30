package com.supertaku.gamachan.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.loans.knownPeople
import com.supertaku.gamachan.loans.left
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.formatPesos

/** What happened with a loan. [LOAN][EntryType.LOAN] itself is none of them, so nothing is picked for it. */
@Composable
internal fun LoanChoice(draft: EntryDraft, accounts: List<AccountRow>, onChange: (EntryDraft) -> Unit) {
    val names = EntryType.LOANS.associateWith { stringResource(it.label) }
    Choice(
        label = stringResource(R.string.loan_what),
        options = EntryType.LOANS,
        selected = draft.type.takeIf { it != EntryType.LOAN },
        name = { names.getValue(it) },
        tag = { "loan_${it.name}" },
        onPick = { onChange(draft.withType(it, accounts)) },
    )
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
                    modifier = Modifier.fillMaxWidth().testTag("new_person"),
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
