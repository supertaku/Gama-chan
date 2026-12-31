package com.supertaku.gamachan.count

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.BankTile
import com.supertaku.gamachan.ui.BigAmount
import com.supertaku.gamachan.ui.Sheet
import com.supertaku.gamachan.ui.SheetHead
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.softer

/** What is really in one account. The difference is saved as a balance correction. */
@Composable
fun FixBalanceSheet(
    form: Form.Count,
    book: Book,
    message: String?,
    onChange: (Form.Count) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    val count = form.draft.counts.single()
    val account = book.accounts.find { it.id == count.accountId } ?: return
    val card = account.kind.isCard
    // What is owed is typed for a card.
    val recorded = book.balance(account).let { if (card) -it else it }
    val amount = parseCentavos(count.typed).takeIf { count.typed.isNotBlank() }
    Sheet(
        title = stringResource(R.string.fix_balance),
        tag = "screen_FixBalance",
        message = message,
        action = stringResource(R.string.save),
        onClose = onClose,
        onSave = onSave,
        unsaved = form.draft != form.start,
        canSave = amount != null,
    ) {
        SheetHead(account.name, stringResource(R.string.count_recorded, formatPesos(recorded))) { BankTile(account) }
        Text(
            stringResource(if (card) R.string.fix_ask_owed else R.string.fix_ask),
            style = MaterialTheme.typography.titleSmall,
        )
        BigAmount(
            count.typed,
            { typed -> onChange(form.copy(draft = form.draft.copy(counts = listOf(count.copy(typed = typed))))) },
            "real_balance",
            focus = true,
        )
        val difference = if (amount == null) 0L else amount - recorded
        Text(
            when {
                difference < 0 -> stringResource(R.string.count_less, formatPesos(-difference))
                difference > 0 -> stringResource(R.string.count_more, formatPesos(difference))
                else -> stringResource(R.string.fix_note)
            },
            Modifier.testTag("fix_difference"),
            style = MaterialTheme.typography.bodySmall,
            color = softer(),
        )
    }
}
