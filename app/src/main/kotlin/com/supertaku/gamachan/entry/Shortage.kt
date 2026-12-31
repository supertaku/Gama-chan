package com.supertaku.gamachan.entry

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.formatPesos

// More taken out of an account than there is in it. It is only a warning, as it may be the balance that is out of date.

/** [account] has only [has], which is [short] less than what is taken out. */
data class Shortage(val account: AccountRow, val has: Long, val short: Long)

/** The entries that take money out of the account they name. */
private val TAKES = setOf(EntryType.EXPENSE, EntryType.TRANSFER, EntryType.REPAY, EntryType.LEND)

/** What the entry takes out of its account, or null when it takes out none or is not complete. */
private fun EntryDraft.takesOut(): Long? {
    if (type !in TAKES || installment) return null
    val fee = if (type == EntryType.TRANSFER) parseCentavos(fee) ?: 0L else 0L
    return parseCentavos(amount)?.takeIf { it > 0 }?.plus(fee)
}

/** The first account these [drafts] together take more out of than there is. */
fun Book.shortage(drafts: List<EntryDraft>): Shortage? = drafts
    .filter { it.accountId != null }
    .groupBy { it.accountId }
    .firstNotNullOfOrNull { (id, taken) ->
        val account = accounts.find { it.id == id && it.kind.isMoney } ?: return@firstNotNullOfOrNull null
        val wanted = taken.sumOf { it.takesOut() ?: 0L }
        // One being changed has taken its old amount out already.
        val before = taken.mapNotNull { draft -> entries.find { it.transaction.id == draft.id }?.toDraft() }
            .filter { it.accountId == id }.sumOf { it.takesOut() ?: 0L }
        val has = balance(account) + before
        if (wanted > 0 && wanted > has) Shortage(account, has, wanted - has) else null
    }

/** "GCash has only ₱300, ₱200 short." [quiet], over a locked phone, says only which account it is. */
@Composable
fun ShortageNote(book: Book, draft: EntryDraft, tag: String = "shortage", quiet: Boolean = false) {
    val short = remember(book, draft) { book.shortage(listOf(draft)) } ?: return
    Text(
        if (quiet) {
            stringResource(R.string.shortage_quiet, short.account.name)
        } else {
            stringResource(R.string.shortage, short.account.name, formatPesos(short.has), formatPesos(short.short))
        },
        Modifier.testTag(tag),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.error,
    )
}
