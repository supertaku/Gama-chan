package com.supertaku.gamachan.log

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.formatPesos
import java.time.LocalDate

/**
 * "Log anything": type an entry and send it to the confirm card. The button on the left opens the full
 * form, for picking instead of typing. Enter starts a new line, for another entry.
 *
 * A row above the bar shows the words that were understood, each to be tapped to make it plain text, or
 * with nothing typed the usual entries. The words are highlighted in the field too.
 */
@Composable
fun LogBar(
    typed: Typed,
    /** Null while the database is being read. */
    book: Book?,
    /** Why something was left in the bar. */
    notice: Int?,
    onType: (String) -> Unit,
    onToggle: (Span) -> Unit,
    onUsual: (EntryDraft) -> Unit,
    onSend: () -> Unit,
    onForm: () -> Unit,
) {
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }

    // Closing the keyboard closes the bar. Without this the field would keep the focus, and the usual
    // entries would stay on Home.
    val keyboardUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var keyboardWasUp by remember { mutableStateOf(false) }
    LaunchedEffect(keyboardUp) {
        if (keyboardWasUp && !keyboardUp && focused) focus.clearFocus()
        keyboardWasUp = keyboardUp
    }

    val today = LocalDate.now()
    val marks = remember(typed, book, today) { highlights(typed.text, typed.plain, book?.accounts.orEmpty(), today) }
    val usual = remember(book, today) { usualEntries(book?.entries.orEmpty(), today) }
    val highlight = Highlight(
        marks.map { it.span },
        SpanStyle(
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            background = MaterialTheme.colorScheme.primaryContainer,
            textDecoration = TextDecoration.Underline,
        ),
    )

    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
            if (notice != null) {
                Text(
                    stringResource(notice),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 8.dp).testTag("log_notice"),
                )
            }
            // The understood words, and the plain ones so that they can be read again.
            val words = (marks.map { it.span to it.meaning } + typed.plain.map { it to null })
                .sortedBy { it.first.start }
            if (words.isNotEmpty()) {
                ChipRow {
                    words.forEachIndexed { index, (span, meaning) ->
                        WordChip(typed.text.substring(span.start, span.end), meaning, "word_$index") { onToggle(span) }
                    }
                }
            } else if (focused && typed.text.isBlank() && book != null && usual.isNotEmpty()) {
                ChipRow {
                    usual.forEachIndexed { index, draft ->
                        SuggestionChip(
                            onClick = {
                                focus.clearFocus()
                                onUsual(draft)
                            },
                            label = { Text(usualLabel(draft, book.accounts)) },
                            modifier = Modifier.testTag("usual_$index"),
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                // The text field has room above its box for a label; the padding lines the buttons up with it.
                FilledTonalIconButton(onForm, Modifier.padding(bottom = 4.dp).size(48.dp).testTag("add_entry")) {
                    Icon(painterResource(R.drawable.ic_add), stringResource(R.string.log_form))
                }
                // Empty, it shows no hint. A screen reader still says what it is for.
                val label = stringResource(R.string.log_label)
                OutlinedTextField(
                    value = typed.text,
                    onValueChange = onType,
                    maxLines = 4,
                    visualTransformation = highlight,
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { focused = it.isFocused }
                        .semantics { if (typed.text.isEmpty()) contentDescription = label }
                        .testTag("log_bar"),
                )
                FilledIconButton(
                    onClick = {
                        focus.clearFocus()
                        onSend()
                    },
                    enabled = book != null && typed.text.isNotBlank(),
                    modifier = Modifier.padding(bottom = 4.dp).size(48.dp).testTag("log_send"),
                ) {
                    Icon(painterResource(R.drawable.ic_send), stringResource(R.string.log_send))
                }
            }
        }
    }
}

/** One row, scrolled sideways, so the bar never grows by more than this. */
@Composable
private fun ChipRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("chip_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** A word and what it was read as, in words. [meaning] is null when the owner made it plain text. */
@Composable
private fun WordChip(text: String, meaning: Meaning?, tag: String, onClick: () -> Unit) {
    val name = stringResource(
        when (meaning) {
            Meaning.AMOUNT -> R.string.meaning_amount
            Meaning.DATE -> R.string.meaning_date
            Meaning.ACTION -> R.string.meaning_action
            Meaning.ACCOUNT -> R.string.meaning_account
            Meaning.CATEGORY -> R.string.meaning_category
            null -> R.string.meaning_text
        },
    )
    val state = stringResource(if (meaning == null) R.string.word_plain else R.string.word_read)
    FilterChip(
        selected = meaning != null,
        onClick = onClick,
        label = { Text(stringResource(R.string.word_chip, text, name)) },
        modifier = Modifier.testTag(tag).semantics { stateDescription = state },
    )
}

/** Such as "coffee P80.00 · Cash". */
@Composable
private fun usualLabel(draft: EntryDraft, accounts: List<AccountRow>): String {
    fun find(id: Long?) = accounts.find { it.id == id }

    val to = find(draft.toId)
    val account = if (draft.type == EntryType.TRANSFER) {
        stringResource(R.string.usual_transfer, find(draft.accountId)?.name.orEmpty(), to?.name.orEmpty())
    } else {
        find(draft.accountId)?.name.orEmpty()
    }
    val kind = stringResource(
        if (to?.kind == AccountKind.CREDIT_CARD && draft.type == EntryType.TRANSFER) {
            R.string.kind_card_payment
        } else {
            draft.type.label
        },
    )
    val name = draft.note.ifBlank { find(draft.categoryId)?.name ?: kind }
    // Money in would otherwise look like money spent.
    val what = if (draft.type == EntryType.INCOME || draft.type == EntryType.REFUND) {
        stringResource(R.string.usual_typed, kind, name)
    } else {
        name
    }
    return stringResource(R.string.usual_entry, what, formatPesos(parseCentavos(draft.amount) ?: 0), account)
}

/** Tinted and underlined, so that it is not by colour alone. */
private data class Highlight(val spans: List<Span>, val style: SpanStyle) : VisualTransformation {
    override fun filter(text: AnnotatedString) = TransformedText(
        buildAnnotatedString {
            append(text)
            spans.filter { it.end <= text.length }.forEach { addStyle(style, it.start, it.end) }
        },
        OffsetMapping.Identity,
    )
}
