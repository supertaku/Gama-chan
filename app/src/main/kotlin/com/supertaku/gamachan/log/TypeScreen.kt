package com.supertaku.gamachan.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.receipt.PhotoNote
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.RoundIcon
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.TextButton

/** All the boxes as one text, a line for each that has something in it, as they would be typed in the log bar. */
fun List<Typed>.joined(): Typed = filter { it.text.isNotBlank() }.fold(Typed()) { all, box ->
    val from = if (all.text.isEmpty()) 0 else all.text.length + 1
    Typed(
        if (from == 0) box.text else all.text + "\n" + box.text,
        all.plain + box.plain.map { Span(it.start + from, it.end + from) },
    )
}

/**
 * For a receipt that could not be read: what is on it is typed here instead, as in the log bar. There is one box, and
 * another for each further entry.
 */
@Composable
fun TypeScreen(
    form: Form.Typing,
    book: Book,
    message: String?,
    onChange: (Form.Typing) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    val boxes = form.boxes
    val some = boxes.any { it.text.isNotBlank() }
    FormScreen(
        title = stringResource(R.string.receipt_type_title),
        tag = "screen_Typing",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = some,
        canSave = some,
    ) {
        PhotoNote(stringResource(R.string.receipt_unreadable), "photo_failed")
        boxes.forEachIndexed { index, typed ->
            key(index) {
                TypeBox(
                    typed = typed,
                    book = book,
                    tag = "type_box_$index",
                    onChange = { next -> onChange(form.copy(boxes = boxes.toMutableList().also { it[index] = next })) },
                    onRemove = if (boxes.size == 1) {
                        null
                    } else {
                        { onChange(form.copy(boxes = boxes.filterIndexed { at, _ -> at != index })) }
                    },
                )
            }
        }
        TextButton(
            { onChange(form.copy(boxes = boxes + Typed())) },
            Modifier.heightIn(min = 48.dp).testTag("type_another"),
            // An empty box is still there to be used.
            enabled = boxes.last().text.isNotBlank(),
        ) { Text(stringResource(R.string.type_another)) }
    }
}

/** One entry. It takes the cursor when it appears, and offers names while it has it. */
@Composable
private fun TypeBox(typed: Typed, book: Book, tag: String, onChange: (Typed) -> Unit, onRemove: (() -> Unit)?) {
    var field by remember { mutableStateOf(TextFieldValue(typed.text, TextRange(typed.text.length))) }
    val shown = if (field.text == typed.text) field else TextFieldValue(typed.text, TextRange(typed.text.length))
    val understood = understood(typed, book, atEnd = shown.selection.end == shown.text.length)
    val today = currentDay()
    val guide = remember(typed, book, today) { book.guide(typed, today) }
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focus) { if (typed.text.isEmpty()) focus.requestFocus() }

    val label = stringResource(R.string.log_label)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = shown,
            onValueChange = { next ->
                field = next
                if (next.text != typed.text) onChange(typed.edit(next.text.take(BOX_LIMIT)))
            },
            placeholder = {
                Text(
                    stringResource(R.string.log_example),
                    Modifier.clearAndSetSemantics {},
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailingIcon = onRemove?.let {
                { RoundIcon(LiveIcons.Cross, stringResource(R.string.remove), Sound.CLOSE, it, Modifier.testTag("${tag}_remove")) }
            },
            supportingText = if (focused) ({ Text(guideText(guide)) }) else null,
            visualTransformation = understood.highlight(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .onFocusChanged { focused = it.isFocused }
                .semantics { if (typed.text.isEmpty()) contentDescription = label }
                .testTag(tag),
        )
        if (focused && guide.step == Step.START) {
            ChipRow(onCard = true) { StartChips(typed, guide) { onChange(typed.edit(it)) } }
        } else if (focused && understood.any) {
            WordRow(understood, typed, book, { onChange(typed.edit(it)) }, { onChange(typed.toggle(it)) }, onCard = true)
        }
    }
}

private const val BOX_LIMIT = 200
