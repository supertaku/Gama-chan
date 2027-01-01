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
import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.plan.held
import com.supertaku.gamachan.plan.keptFor
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.formatPesos

// More taken out of an account than there is in it. It is said before Save, which refuses it.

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

/** What is taken out of [account], and what it [has] before that. */
private data class Taken(val account: AccountRow, val wanted: Long, val has: Long)

private fun Book.taken(drafts: List<EntryDraft>): List<Taken> = drafts
    // One that a balance correction has counted already takes nothing more out.
    .filter { it.accountId != null && it.countedAlready(this) == null }
    .groupBy { it.accountId }
    .mapNotNull { (id, taken) ->
        val account = accounts.find { it.id == id && it.kind.isMoney } ?: return@mapNotNull null
        // One being changed has taken its old amount out already.
        val before = taken.mapNotNull { draft -> entries.find { it.transaction.id == draft.id }?.toDraft() }
            .filter { it.accountId == id }.sumOf { it.takesOut() ?: 0L }
        Taken(account, taken.sumOf { it.takesOut() ?: 0L }, balance(account) + before)
    }
    .filter { it.wanted > 0 }

/** The first account these [drafts] together take more out of than there is. */
fun Book.shortage(drafts: List<EntryDraft>): Shortage? = taken(drafts)
    .firstOrNull { it.wanted > it.has }
    ?.let { Shortage(it.account, it.has, it.wanted - it.has) }

/** [amount] of what is taken out of [account] is kept there for something [names] says. */
data class KeptUsed(val account: AccountRow, val amount: Long, val names: String)

/**
 * The first account where these [drafts] use money that is kept for something else. What the payments [paying] and the
 * goals of a transfer have there is theirs to use.
 */
fun Book.keptUsed(drafts: List<EntryDraft>, paying: Set<BillDue> = emptySet()): KeptUsed? {
    val takes = taken(drafts)
    if (takes.isEmpty()) return null
    val theirs = drafts.filter { it.type == EntryType.TRANSFER }.mapNotNull { it.goalId }.toSet()
    val held = held().filter { it.bill !in paying && it.goalId !in theirs }.groupBy { it.accountId }
    return takes.firstNotNullOfOrNull { (account, wanted, has) ->
        val kept = held[account.id] ?: return@firstNotNullOfOrNull null
        val over = kept.sumOf { it.amount } - (has - wanted)
        if (over > 0) KeptUsed(account, minOf(over, wanted), keptFor(kept)) else null
    }
}

/**
 * "GCash has only ₱300, ₱200 short.", or that it uses money kept for something, which can still be saved. [paying] is
 * the payment it makes. [quiet], over a locked phone, says only which account it is.
 */
@Composable
fun ShortageNote(book: Book, draft: EntryDraft, tag: String = "shortage", quiet: Boolean = false, paying: BillDue? = null) {
    val short = remember(book, draft) { book.shortage(listOf(draft)) }
    val kept = remember(book, draft, paying) { book.keptUsed(listOf(draft), setOfNotNull(paying)) }
    val said = when {
        short != null && quiet -> stringResource(R.string.shortage_quiet, short.account.name)
        short != null -> stringResource(R.string.shortage, short.account.name, formatPesos(short.has), formatPesos(short.short))
        kept != null && quiet -> stringResource(R.string.uses_kept_quiet)
        kept != null -> stringResource(R.string.uses_kept, formatPesos(kept.amount), kept.names, kept.account.name)
        else -> return
    }
    Text(
        said,
        Modifier.testTag(if (short != null) tag else tag + "_kept"),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.error,
    )
}
