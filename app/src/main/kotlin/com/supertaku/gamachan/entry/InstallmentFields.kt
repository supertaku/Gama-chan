package com.supertaku.gamachan.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.formatTypedPesos
import com.supertaku.gamachan.ui.monthName
import com.supertaku.gamachan.ui.shortDay
import java.time.LocalDate
import java.time.YearMonth

/** The months of an installment, the month it starts, and what a month comes to. */
@Composable
fun InstallmentFields(draft: EntryDraft, onChange: (EntryDraft) -> Unit) {
    val running = draft.type == EntryType.RUNNING

    OutlinedTextField(
        value = draft.months,
        onValueChange = { typed -> onChange(draft.copy(months = typed.filter(Char::isDigit).take(3))) },
        label = { Text(stringResource(if (running) R.string.field_months_left else R.string.field_months)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth().testTag("months"),
    )

    // A running one may be behind, so the months just past are offered too.
    val base = YearMonth.from(LocalDate.ofEpochDay(draft.date))
    val picked = draft.firstMonth?.let(YearMonth::parse)
    val near = ((if (running) -2L else 0L)..3L).map { base.plusMonths(it) }
    Choice(
        label = stringResource(if (running) R.string.field_first_unpaid else R.string.field_first_month),
        options = (near + listOfNotNull(picked)).distinct().sorted(),
        selected = picked,
        name = { monthName(it) },
        tag = { "month_$it" },
        onPick = { onChange(draft.copy(firstMonth = it.toString())) },
    )

    draft.shares()?.let { shares ->
        Text(
            if (shares.each == shares.last) {
                stringResource(R.string.share_month, formatTypedPesos(shares.each))
            } else {
                stringResource(R.string.share_last, formatTypedPesos(shares.each), formatTypedPesos(shares.last))
            },
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.testTag("share"),
        )
    }
}

/** Marking an installment as cancelled or paid off, on a day the owner picks. */
@Composable
fun EndedFields(draft: EntryDraft, onChange: (EntryDraft) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val ended = draft.endedOn

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (ended == null) {
            TextButton({ picking = true }, Modifier.heightIn(min = 48.dp).testTag("ended_mark")) {
                Text(stringResource(R.string.ended_mark))
            }
            Text(
                stringResource(R.string.ended_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                stringResource(R.string.ended_line, shortDay(LocalDate.ofEpochDay(ended), LocalDate.now())),
                modifier = Modifier.testTag("ended_line"),
            )
            val clear = { onChange(draft.copy(endedOn = null)) }
            TextButton(clear, Modifier.heightIn(min = 48.dp).testTag("ended_clear")) {
                Text(stringResource(R.string.ended_clear))
            }
        }
    }

    if (picking) {
        // No day is picked to begin with: it is never guessed.
        EntryDatePicker(
            initial = null,
            first = LocalDate.ofEpochDay(draft.date),
            onPick = { onChange(draft.copy(endedOn = it.toEpochDay())) },
            onClose = { picking = false },
        )
    }
}
