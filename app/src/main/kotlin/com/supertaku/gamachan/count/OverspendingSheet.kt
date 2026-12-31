package com.supertaku.gamachan.count

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.BankTile
import com.supertaku.gamachan.ui.BigAmount
import com.supertaku.gamachan.ui.Sheet
import com.supertaku.gamachan.ui.SheetHead
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.softer
import kotlin.math.abs

/**
 * Asked before spending of more than is safe to spend is saved: what is really in the account, now that it is bought.
 * Both are saved together, so the records are right again. Closing it goes back to what was typed.
 */
@Composable
fun OverspendingSheet(
    form: Form.Overspending,
    book: Book,
    message: String?,
    onChange: (Form.Overspending) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    val title = stringResource(R.string.over_safe_title)
    Sheet(
        title = title,
        tag = "screen_Overspending",
        message = message,
        action = stringResource(R.string.save),
        onClose = onClose,
        onSave = onSave,
        // Nothing to ask: what was typed for the entry is still on the form this goes back to.
        unsaved = false,
        canSave = form.counts.all { it.typed.isNotBlank() && parseCentavos(it.typed) != null },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(
                if (form.safe == 0L) {
                    stringResource(R.string.over_safe_none, formatPesos(form.spent))
                } else {
                    stringResource(R.string.over_safe_by, formatPesos(form.spent), formatPesos(form.spent - form.safe))
                },
                Modifier.testTag("over_safe"),
                style = MaterialTheme.typography.bodyMedium,
                color = softer(),
            )
        }
        form.counts.forEachIndexed { index, count ->
            val account = book.accounts.find { it.id == count.accountId } ?: return@forEachIndexed
            key(count.accountId) {
                RealBalance(form, count, account, book, focus = index == 0) { typed ->
                    onChange(form.copy(counts = form.counts.map { if (it.accountId == count.accountId) it.copy(typed = typed) else it }))
                }
            }
        }
    }
}

@Composable
private fun RealBalance(
    form: Form.Overspending,
    count: CashCount,
    account: AccountRow,
    book: Book,
    focus: Boolean,
    onType: (String) -> Unit,
) {
    val card = account.kind.isCard
    val before = book.balance(account).let { if (card) -it else it }
    val after = remember(book, form.under, account) { book.recordedAfter(account, form.under.typedCards) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SheetHead(account.name, stringResource(R.string.count_recorded, formatPesos(before))) { BankTile(account) }
        Text(
            stringResource(if (card) R.string.over_ask_owed else R.string.over_ask),
            style = MaterialTheme.typography.titleSmall,
        )
        BigAmount(count.typed, onType, "real_balance_${account.id}", focus = focus)
        val typed = parseCentavos(count.typed).takeIf { count.typed.isNotBlank() }
        Text(
            when {
                typed == null -> stringResource(R.string.over_note)
                typed == after -> stringResource(R.string.over_matches)
                else -> stringResource(R.string.over_difference, formatPesos(abs(typed - after)))
            },
            Modifier.testTag("over_difference_${account.id}"),
            style = MaterialTheme.typography.bodySmall,
            color = softer(),
        )
    }
}
