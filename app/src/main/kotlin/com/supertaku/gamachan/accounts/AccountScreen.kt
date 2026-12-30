package com.supertaku.gamachan.accounts

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.supertaku.gamachan.R
import com.supertaku.gamachan.cards.CardSection
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.DiscardDialog
import com.supertaku.gamachan.ui.ForSpendingSwitch
import com.supertaku.gamachan.ui.FormScreen

private val KINDS = mapOf(
    AccountKind.CASH to R.string.type_cash,
    AccountKind.BANK to R.string.type_bank,
    AccountKind.EWALLET to R.string.type_ewallet,
    AccountKind.CREDIT_CARD to R.string.type_credit_card,
)

/**
 * Adds an account, or changes one. Its kind is picked once and there is no delete. A saved card also shows
 * its installments, and leads to the entries that belong to it.
 */
@Composable
fun AccountScreen(
    details: AccountDetails,
    book: Book?,
    message: String?,
    onChange: (AccountDetails) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    onEntry: (EntryDraft) -> Unit,
) {
    val new = details.id == null
    val card = details.kind == AccountKind.CREDIT_CARD
    val saved = book?.accounts?.find { it.id == details.id }

    // The entry waiting to be opened while the owner is asked about changes not saved.
    var leaving by remember { mutableStateOf<EntryDraft?>(null) }
    leaving?.let { draft ->
        DiscardDialog(onDiscard = { onEntry(draft) }, onKeep = { leaving = null })
    }

    FormScreen(
        title = stringResource(if (new) R.string.account_new else R.string.account_edit),
        tag = "screen_Account",
        message = message,
        onClose = onClose,
        onSave = onSave,
    ) {
        OutlinedTextField(
            value = details.name,
            onValueChange = { onChange(details.copy(name = it.take(40))) },
            label = { Text(stringResource(R.string.account_name)) },
            placeholder = { Text(stringResource(R.string.account_name_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().testTag("account_name"),
        )

        if (new) {
            val resources = LocalResources.current
            Choice(
                label = null,
                options = KINDS.keys.toList(),
                selected = details.kind,
                name = { resources.getString(KINDS.getValue(it)) },
                tag = { "kind_${it.name}" },
                onPick = { onChange(details.copy(kind = it)) },
            )
            OutlinedTextField(
                value = details.balance,
                onValueChange = { onChange(details.copy(balance = it.take(20))) },
                label = { Text(stringResource(if (card) R.string.amount_owed else R.string.amount_balance)) },
                prefix = { Text(stringResource(R.string.peso_prefix)) },
                placeholder = { Text("0") },
                supportingText = if (card) {
                    { Text(stringResource(R.string.card_note)) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().testTag("account_balance"),
            )
        } else {
            Text(stringResource(R.string.account_kind, stringResource(KINDS.getValue(details.kind))))
        }

        if (card) {
            OutlinedTextField(
                value = details.dueDay,
                onValueChange = { typed -> onChange(details.copy(dueDay = typed.filter(Char::isDigit).take(2))) },
                label = { Text(stringResource(R.string.due_day)) },
                supportingText = { Text(stringResource(R.string.due_day_note)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().testTag("due_day"),
            )
        } else {
            ForSpendingSwitch(
                checked = details.forSpending,
                onChange = { onChange(details.copy(forSpending = it)) },
                modifier = Modifier.testTag("account_spending"),
            )
        }

        if (card && book != null && saved != null) {
            CardSection(book, saved) { draft ->
                if (details != saved.toDetails()) leaving = draft else onEntry(draft)
            }
        }
    }
}
