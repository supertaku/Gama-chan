package com.supertaku.gamachan.plan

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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.entry.AccountChoice
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.CategoryChoice
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatTypedPesos
import com.supertaku.gamachan.ui.spot
import com.supertaku.gamachan.ui.troubled
import java.time.LocalDate

/** How an installment is paid: on a card or pay later account, or straight to the store or person who sold it. */
@Composable
internal fun InstallmentWay(onCard: Boolean, onOther: () -> Unit) {
    Choice(
        label = stringResource(R.string.installment_way),
        options = listOf(true, false),
        selected = onCard,
        name = { stringResource(if (it) R.string.installment_by_card else R.string.installment_direct) },
        tag = { if (it) "way_card" else "way_direct" },
        onPick = { if (it != onCard) onOther() },
    )
}

/** Something paid off bit by bit from the owner's own money. Each payment is then kept apart as a bill is. */
@Composable
internal fun DirectInstallmentFields(draft: PlannedDraft, book: Book, onChange: (PlannedDraft) -> Unit) {
    val accounts = book.accounts
    val today = currentDay()
    OutlinedTextField(
        value = draft.name,
        onValueChange = { onChange(draft.copy(name = it.take(60))) },
        label = { Text(stringResource(R.string.field_what)) },
        placeholder = { Text(stringResource(R.string.field_what_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        isError = troubled(Spot.NAME),
        modifier = Modifier.spot(Spot.NAME).fillMaxWidth().testTag("planned_name"),
    )
    MoneyField(draft.amount, R.string.installment_each_payment, "planned_amount") { onChange(draft.copy(amount = it)) }
    CountField(draft.payments, R.string.installment_all_payments, "planned_payments", Spot.PAYMENTS) {
        onChange(draft.copy(payments = it))
    }
    CountField(draft.paid, R.string.field_paid_already, "planned_paid", Spot.PAID) { onChange(draft.copy(paid = it)) }
    LeftToPay(draft)
    DateButton(
        label = R.string.installment_next,
        date = LocalDate.ofEpochDay(draft.due),
        first = today.minusYears(1),
        last = today.plusYears(2),
        onPick = { onChange(draft.copy(due = it.toEpochDay())) },
    )
    Choice(
        label = stringResource(R.string.repeat_label),
        options = listOf(Repeat.MONTHLY, Repeat.PAYDAY),
        selected = draft.repeat,
        name = { stringResource(it.label) },
        tag = { "repeat_${it.name}" },
        onPick = { onChange(draft.copy(repeat = it)) },
    )
    AccountChoice(
        label = R.string.field_paid_from,
        options = draft.accountChoices(accounts),
        selected = draft.accountId,
        tag = "account",
        onPick = { onChange(draft.copy(accountId = it)) },
    )
    CategoryChoice(stringResource(R.string.field_category), draft.categoryChoices(accounts), draft.categoryId) {
        onChange(draft.copy(categoryId = it))
    }
}

@Composable
private fun CountField(value: String, label: Int, tag: String, spot: Spot, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { typed -> onChange(typed.filter(Char::isDigit).take(3)) },
        label = { Text(stringResource(label)) },
        placeholder = { Text("0") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        isError = troubled(spot),
        modifier = Modifier.spot(spot).fillMaxWidth().testTag(tag),
    )
}

/** What all the payments still to make come to, said as it is typed. */
@Composable
private fun LeftToPay(draft: PlannedDraft) {
    val each = parseCentavos(draft.amount)?.takeIf { it > 0 } ?: return
    val left = (draft.payments.toIntOrNull() ?: return) - (draft.paid.toIntOrNull() ?: 0)
    if (left <= 0) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(R.string.total_left, formatTypedPesos(each * left)),
            Modifier.testTag("total"),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            stringResource(R.string.installment_direct_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
