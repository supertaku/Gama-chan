package com.supertaku.gamachan.count

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.formatPesos
import java.time.LocalDate

@Composable
fun CountScreen(
    form: Form.Count,
    book: Book,
    message: String?,
    onChange: (Form.Count) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    FormScreen(
        title = stringResource(if (form.draft.afterGap) R.string.gap_title else R.string.count_title),
        tag = "screen_Count",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = form.draft != form.start,
    ) {
        Text(stringResource(if (form.draft.afterGap) R.string.gap_note else R.string.count_note))
        val today = LocalDate.now()
        if (form.draft.afterGap && remember(book, today) { book.somethingUnconfirmed(today) }) {
            Text(
                stringResource(R.string.gap_unconfirmed),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("gap_unconfirmed"),
            )
        }
        form.draft.counts.forEach { count ->
            key(count.accountId) {
                val account = book.accounts.find { it.id == count.accountId }
                if (account != null) {
                    // What is owed is typed for a card.
                    val balance = book.balance(account)
                    val recorded = if (account.kind == AccountKind.CREDIT_CARD) -balance else balance
                    CountBox(account.name, count.typed, recorded) { typed ->
                        val counts = form.draft.counts.map {
                            if (it.accountId == count.accountId) it.copy(typed = typed) else it
                        }
                        onChange(form.copy(draft = form.draft.copy(counts = counts)))
                    }
                }
            }
        }
    }
}

// What is recorded stands under the box, with how far what is typed is from it, to catch a slip.
@Composable
private fun CountBox(name: String, typed: String, recorded: Long, onType: (String) -> Unit) {
    val amount = parseCentavos(typed).takeIf { typed.isNotBlank() }
    val difference = if (amount == null) 0L else amount - recorded
    val note = listOfNotNull(
        stringResource(R.string.count_recorded, formatPesos(recorded)),
        when {
            difference < 0 -> stringResource(R.string.count_less, formatPesos(-difference))
            difference > 0 -> stringResource(R.string.count_more, formatPesos(difference))
            else -> null
        },
    ).joinToString(" · ")

    OutlinedTextField(
        value = typed,
        onValueChange = { onType(it.take(20)) },
        label = { Text(name) },
        prefix = { Text(stringResource(R.string.peso_prefix)) },
        supportingText = { Text(note) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth().testTag("count_$name"),
    )
}

/** Home's offer, after days away, to type balances again. */
@Composable
fun BackCard(onRetype: () -> Unit, onSkip: () -> Unit, modifier: Modifier = Modifier) {
    FloatingCard(modifier.testTag("gap_card")) {
        CardHeading(stringResource(R.string.gap_title))
        Text(stringResource(R.string.gap_card_note))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onRetype, Modifier.heightIn(min = 48.dp).testTag("gap_retype")) {
                Text(stringResource(R.string.gap_title))
            }
            TextButton(onSkip, Modifier.heightIn(min = 48.dp).testTag("gap_skip")) {
                Text(stringResource(R.string.gap_skip))
            }
        }
    }
}

/** Home's quiet offer to count cash. */
@Composable
fun CoinCountCard(onCount: () -> Unit, onNotNow: () -> Unit, modifier: Modifier = Modifier) {
    FloatingCard(modifier.testTag("count_card")) {
        CardHeading(stringResource(R.string.count_title))
        Text(stringResource(R.string.count_card_note))
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(onCount, Modifier.heightIn(min = 48.dp).testTag("count_now")) {
                Text(stringResource(R.string.count_now))
            }
            TextButton(onNotNow, Modifier.heightIn(min = 48.dp).testTag("count_not_now")) {
                Text(stringResource(R.string.count_not_now))
            }
        }
    }
}
