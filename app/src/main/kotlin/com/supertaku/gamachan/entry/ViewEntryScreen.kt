package com.supertaku.gamachan.entry

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.history.accountNames
import com.supertaku.gamachan.history.color
import com.supertaku.gamachan.history.describe
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatDay

/** An entry the form cannot change yet. */
@Composable
fun ViewEntryScreen(
    id: Long,
    book: Book,
    message: String?,
    onDelete: (Long) -> Unit,
    onClose: () -> Unit,
) {
    FormScreen(
        title = stringResource(R.string.entry_view),
        tag = "screen_View",
        message = message,
        onClose = onClose,
        onSave = null,
    ) {
        // Gone for a moment after it is deleted.
        val entry = book.entries.find { it.transaction.id == id } ?: return@FormScreen
        val resources = LocalResources.current
        val today = currentDay()
        val words = describe(resources, entry, accountNames(resources, book.accounts, book.settings.names), today)

        Text(words.title, style = MaterialTheme.typography.titleLarge)
        Text(words.amount, style = MaterialTheme.typography.headlineMedium, color = words.way.color())
        Text(words.detail)
        Text(formatDay(resources, entry.transaction.date, today))
        Text(stringResource(R.string.view_only), color = MaterialTheme.colorScheme.onSurfaceVariant)
        DeleteButton { onDelete(id) }
    }
}
