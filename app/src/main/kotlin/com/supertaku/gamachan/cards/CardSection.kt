package com.supertaku.gamachan.cards

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.toDraft
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.theme.CategoryLook
import java.time.LocalDate

/** A card's installments and what can be added to it. [onEntry] opens the entry form. */
@Composable
fun CardSection(book: Book, card: AccountRow, onEntry: (EntryDraft) -> Unit) {
    val resources = LocalResources.current
    val today = LocalDate.now()

    Column {
        CardHeading(stringResource(R.string.installments_header))
        val installments = book.installments(card, today)
        if (installments.isEmpty()) Text(stringResource(R.string.installments_none))
        installments.forEach { installment ->
            val entry = installment.entry
            val id = entry.transaction.id
            key(id) {
                val categoryId = (entry.transaction.event as Event.Installment).category.id
                val category = book.accounts.find { it.id == categoryId }
                val months = installment.left.months
                ItemRow(
                    name = entry.note.ifBlank { category?.name.orEmpty() },
                    note = stringResource(
                        R.string.installment_line,
                        formatPesos(installment.share),
                        resources.getQuantityString(R.plurals.months_left, months, months),
                    ),
                    amount = formatPesos(installment.left.amount),
                    onClick = { entry.toDraft()?.let(onEntry) },
                    modifier = Modifier.testTag("installment_$id"),
                ) { CategoryTile(category?.look ?: CategoryLook.OTHER) }
            }
        }

        fun add(type: EntryType) = onEntry(EntryDraft(date = today.toEpochDay(), type = type, accountId = card.id))
        TextButton({ add(EntryType.RUNNING) }, Modifier.heightIn(min = 48.dp).testTag("add_running")) {
            Text(stringResource(R.string.add_running))
        }
        TextButton({ add(EntryType.CHARGE) }, Modifier.heightIn(min = 48.dp).testTag("add_charge")) {
            Text(stringResource(R.string.add_charge))
        }
    }
}
