package com.supertaku.gamachan.entry

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.ui.CategoryChoice
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.FieldLabel
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.formatDay
import java.time.LocalDate

private const val DAY_MILLIS = 86_400_000L

@Composable
fun EntryScreen(
    draft: EntryDraft,
    accounts: List<AccountRow>,
    message: String?,
    onChange: (EntryDraft) -> Unit,
    onSave: () -> Unit,
    onDelete: (Long) -> Unit,
    onClose: () -> Unit,
    /** Something was changed, so closing asks first. */
    unsaved: Boolean,
) {
    FormScreen(
        title = stringResource(if (draft.id == null) R.string.entry_new else R.string.entry_edit),
        tag = "screen_Entry",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = unsaved,
    ) {
        EntryFields(draft, accounts, onChange)

        val id = draft.id
        if (id != null) DeleteButton { onDelete(id) }
    }
}

/**
 * The fields of one entry, used by the form and by a card on the confirm screen. A hint is shown under
 * the account, destination or category it is about. With [fixedType] the type cannot be changed, as when
 * paying a bill.
 */
@Composable
fun EntryFields(
    draft: EntryDraft,
    accounts: List<AccountRow>,
    onChange: (EntryDraft) -> Unit,
    accountHint: String? = null,
    categoryHint: String? = null,
    toHint: String? = null,
    fixedType: Boolean = false,
) {
    val opening = draft.type == EntryType.OPENING
    val account = accounts.find { it.id == draft.accountId }
    if (opening) {
        Text(stringResource(R.string.kind_opening_balance))
        Text(stringResource(R.string.field_account, account?.name.orEmpty()))
    } else if (!fixedType) {
        val resources = LocalResources.current
        Choice(
            label = null,
            options = EntryType.entries.filter { it != EntryType.OPENING },
            selected = draft.type,
            name = { resources.getString(it.label) },
            tag = { "type_${it.name}" },
            onPick = { onChange(draft.withType(it, accounts)) },
        )
    }

    AmountField(
        value = draft.amount,
        label = when {
            !opening -> R.string.field_amount
            account?.kind == AccountKind.CREDIT_CARD -> R.string.field_opening_owed
            else -> R.string.field_opening_money
        },
        tag = "amount",
        onChange = { onChange(draft.copy(amount = it)) },
    )

    if (!opening) {
        AccountChoice(
            label = accountLabel(draft.type),
            options = draft.accountChoices(accounts),
            selected = draft.accountId,
            tag = "account",
            // A transfer cannot go back to where it came from.
            onPick = { onChange(draft.copy(accountId = it, toId = draft.toId.takeIf { to -> to != it })) },
        )
        if (accountHint != null) Hint(accountHint, "account_hint")
    }
    if (draft.type == EntryType.TRANSFER) {
        AccountChoice(
            label = R.string.field_to,
            options = draft.toChoices(accounts),
            selected = draft.toId,
            tag = "to",
            onPick = { onChange(draft.copy(toId = it)) },
        )
        if (toHint != null) Hint(toHint, "to_hint")
        if (draft.takesFee(accounts)) {
            AmountField(draft.fee, R.string.field_fee, "fee") { onChange(draft.copy(fee = it)) }
        }
    }
    val categories = draft.categoryChoices(accounts)
    if (categories.isNotEmpty()) {
        CategoryChoice(stringResource(R.string.field_category), categories, draft.categoryId) {
            onChange(draft.copy(categoryId = it))
        }
        if (categoryHint != null) Hint(categoryHint, "category_hint")
    }

    DateField(LocalDate.ofEpochDay(draft.date)) { onChange(draft.copy(date = it.toEpochDay())) }

    if (!opening) {
        OutlinedTextField(
            value = draft.note,
            onValueChange = { onChange(draft.copy(note = it.take(100))) },
            label = { Text(stringResource(R.string.field_note)) },
            placeholder = { Text(stringResource(R.string.field_note_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().testTag("note"),
        )
    }
}

/** What the account of this type of entry is called. */
@StringRes
fun accountLabel(type: EntryType): Int = when (type) {
    EntryType.EXPENSE -> R.string.field_paid_from
    EntryType.INCOME -> R.string.field_goes_into
    EntryType.REFUND -> R.string.field_goes_back
    else -> R.string.field_from
}

@Composable
private fun Hint(text: String, tag: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.testTag(tag),
    )
}

@Composable
private fun AmountField(value: String, @StringRes label: Int, tag: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(20)) },
        label = { Text(stringResource(label)) },
        prefix = { Text(stringResource(R.string.peso_prefix)) },
        singleLine = true,
        textStyle = MaterialTheme.typography.headlineSmall,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

/** No account is picked for the owner: the last one used is never filled in quietly. */
@Composable
private fun AccountChoice(
    @StringRes label: Int,
    options: List<AccountRow>,
    selected: Long?,
    tag: String,
    onPick: (Long) -> Unit,
) {
    Choice(
        label = stringResource(label),
        options = options,
        selected = options.find { it.id == selected },
        name = { it.name },
        tag = { "${tag}_${it.id}" },
        onPick = { onPick(it.id) },
    )
    if (options.isEmpty()) Text(stringResource(R.string.no_accounts))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(date: LocalDate, onPick: (LocalDate) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val today = LocalDate.now()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(R.string.field_date))
        OutlinedButton({ picking = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("date")) {
            Text(formatDay(LocalResources.current, date, today))
        }
    }

    if (picking) {
        // The picker counts in UTC, so days are turned into milliseconds without any time zone.
        val last = today.toEpochDay() * DAY_MILLIS
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.toEpochDay() * DAY_MILLIS,
            yearRange = 2000..maxOf(today.year, date.year),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= last
                override fun isSelectableYear(year: Int) = year <= today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(it / DAY_MILLIS)) }
                        picking = false
                    },
                    modifier = Modifier.testTag("date_ok"),
                ) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = {
                TextButton({ picking = false }) { Text(stringResource(R.string.cancel)) }
            },
        ) {
            DatePicker(state)
        }
    }
}

/** Deleting asks first, with [title] and [text]. */
@Composable
fun DeleteButton(
    @StringRes title: Int = R.string.delete_title,
    @StringRes text: Int = R.string.delete_text,
    onDelete: () -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }

    TextButton({ asking = true }, Modifier.heightIn(min = 48.dp).testTag("delete")) {
        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(title)) },
            text = { Text(stringResource(text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        asking = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("confirm_delete"),
                ) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton({ asking = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
