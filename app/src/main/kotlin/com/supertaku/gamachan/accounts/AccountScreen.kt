package com.supertaku.gamachan.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.entry.AccountChoice
import com.supertaku.gamachan.entry.DeleteButton
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.ForSpendingSwitch
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.spot
import com.supertaku.gamachan.ui.troubled

internal val KINDS = mapOf(
    AccountKind.CASH to R.string.type_cash,
    AccountKind.BANK to R.string.type_bank,
    AccountKind.EWALLET to R.string.type_ewallet,
    AccountKind.CREDIT_CARD to R.string.type_credit_card,
    AccountKind.PAY_LATER to R.string.type_pay_later,
)

/**
 * Adds an account, or changes one. Its kind is picked once. One that nothing was recorded with can be deleted, and any
 * other closed, when what is left in it goes to the account the owner picks.
 */
@Composable
fun AccountScreen(
    details: AccountDetails,
    start: AccountDetails,
    book: Book?,
    message: String?,
    onChange: (AccountDetails) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    onDelete: () -> Unit,
    /** Closes it, with the id of the account that gets what is left in it, if anything is. */
    onCloseAccount: (Long?) -> Unit,
) {
    val new = details.id == null
    val card = details.kind.isCard
    val saved = book?.accounts?.find { it.id == details.id }

    FormScreen(
        title = stringResource(if (new) R.string.account_new else R.string.account_edit),
        tag = "screen_Account",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = details != start,
    ) {
        OutlinedTextField(
            value = details.name,
            onValueChange = { onChange(details.copy(name = it.take(40))) },
            label = { Text(stringResource(R.string.account_name)) },
            placeholder = { Text(stringResource(R.string.account_name_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            isError = troubled(Spot.NAME),
            modifier = Modifier.spot(Spot.NAME).fillMaxWidth().testTag("account_name"),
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
                isError = troubled(Spot.AMOUNT),
                modifier = Modifier.spot(Spot.AMOUNT).fillMaxWidth().testTag("account_balance"),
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
                isError = troubled(Spot.DUE_DAY),
                modifier = Modifier.spot(Spot.DUE_DAY).fillMaxWidth().testTag("due_day"),
            )
        } else {
            ForSpendingSwitch(
                checked = details.forSpending,
                onChange = { onChange(details.copy(forSpending = it)) },
                modifier = Modifier.testTag("account_spending"),
            )
        }

        if (book != null && saved != null && !saved.hidden) {
            if (remember(book, saved) { book.canDelete(saved) }) {
                DeleteButton(R.string.account_delete_title, R.string.account_delete_text, onDelete)
            } else {
                CloseAccount(saved, book, onCloseAccount)
            }
        }
    }
}

/** Asks where what is left in the account goes, before it is closed. */
@Composable
private fun CloseAccount(account: AccountRow, book: Book, onClose: (Long?) -> Unit) {
    val today = currentDay()
    var asking by rememberSaveable { mutableStateOf(false) }
    var target by rememberSaveable { mutableStateOf<Long?>(null) }
    val owed = if (account.kind.isCard) maxOf(0L, -book.balance(account)) else 0L
    TextButton({ asking = true }, Modifier.heightIn(min = 48.dp).testTag("close_account")) {
        Text(stringResource(R.string.account_close), color = MaterialTheme.colorScheme.error)
    }
    if (!asking) return

    val left = remember(book, account, today) { book.leftIn(account, today) }
    val others = book.accounts.filter { it.kind.isMoney && !it.hidden && it.id != account.id }
    val moves = left.any && owed == 0L
    AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.account_close_title, account.name)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (owed > 0) {
                    Text(stringResource(R.string.account_close_owed, formatPesos(owed)))
                } else {
                    Text(stringResource(R.string.account_close_text))
                }
                if (moves) {
                    val what = listOfNotNull(
                        if (left.money > 0) stringResource(R.string.account_close_left, formatPesos(left.money)) else null,
                        if (left.bills.isEmpty()) null else stringResource(R.string.account_close_bills, left.bills.joinToString()),
                        if (left.goals.isEmpty()) {
                            null
                        } else {
                            stringResource(R.string.account_close_goals, left.goals.joinToString { it.goal.name })
                        },
                    )
                    Text(what.joinToString("\n"), fontWeight = FontWeight.SemiBold)
                    AccountChoice(R.string.account_close_to, others, target, "close_to") { target = it }
                }
            }
        },
        confirmButton = {
            if (owed == 0L) {
                TextButton(
                    onClick = {
                        asking = false
                        onClose(target.takeIf { moves })
                    },
                    enabled = !moves || target != null,
                    modifier = Modifier.testTag("confirm_close"),
                    sound = Sound.DELETE,
                ) { Text(stringResource(R.string.account_close)) }
            }
        },
        dismissButton = {
            TextButton({ asking = false }, sound = Sound.CLOSE) {
                Text(stringResource(if (owed > 0) R.string.ok else R.string.cancel))
            }
        },
    )
}
