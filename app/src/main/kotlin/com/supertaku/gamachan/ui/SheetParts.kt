package com.supertaku.gamachan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Event

// What the sheets for a bill, a goal, a person, an installment and a payday are made of.

/** What the sheet is about: its tile, its name and a word on how it stands. */
@Composable
internal fun SheetHead(name: String, note: String, noteColor: Color = softer(), tile: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        tile()
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            if (note.isNotEmpty()) {
                Text(note, style = MaterialTheme.typography.bodySmall, color = noteColor, modifier = Modifier.testTag("sheet_note"))
            }
        }
    }
}

/** The one amount a sheet is about, with what it is under it. */
@Composable
internal fun SheetAmount(text: String, note: String, tag: String) {
    Column {
        val style = MaterialTheme.typography.displaySmall
        Text(text, Modifier.oneLine(style.fontSize).testTag(tag), style = style)
        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodyMedium, color = softer())
    }
}

/**
 * The amount as large as on the card of a typed entry, to be typed over. The dashed line under it says that it
 * can. With [focus] the keyboard is up at once, for an amount that is always the owner's to type.
 */
@Composable
internal fun BigAmount(value: String, onChange: (String) -> Unit, tag: String, focus: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    // Smaller once it is long, so that all of it stays in view.
    val style = with(MaterialTheme.typography) { if (value.length > 9) headlineLarge else displaySmall }
    val label = stringResource(R.string.field_amount)
    val asked = remember { FocusRequester() }
    var typed by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    // Filled in from elsewhere, such as by picking an account.
    if (typed.text != value) typed = TextFieldValue(value, TextRange(value.length))
    var was by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (focus && !was) asked.requestFocus()
        was = true
    }
    // An amount that was filled in is typed over: a tap picks all of it.
    val touch = remember { MutableInteractionSource() }
    val focused by touch.collectIsFocusedAsState()
    LaunchedEffect(focused) {
        if (focused) typed = typed.copy(selection = TextRange(0, typed.text.length))
    }
    BasicTextField(
        value = typed,
        onValueChange = { next ->
            if (next.text.length <= AMOUNT_LIMIT) {
                val changed = next.text != typed.text
                typed = next
                if (changed) onChange(next.text)
            }
        },
        singleLine = true,
        textStyle = style.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        interactionSource = touch,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(asked)
            .testTag(tag)
            .semantics { contentDescription = label },
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().dashedUnder(colors.outline).padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(PESO, Modifier.padding(end = 4.dp), style = style, color = colors.onSurfaceVariant)
                field()
            }
        },
    )
}

private const val AMOUNT_LIMIT = 20

/** The sign, in the whole app, of something that can be tapped to change it. */
internal fun Modifier.dashedUnder(color: Color): Modifier = drawBehind {
    val dash = 4.dp.toPx()
    drawLine(
        color,
        Offset(0f, size.height),
        Offset(size.width, size.height),
        strokeWidth = 1.5.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash * 0.75f)),
    )
}

/** One thing that happened: what and when, and the amount. */
@Composable
internal fun Movement(what: String, amount: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 32.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(what, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = softer())
        Text(amount, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** What an account or a loan started with, always after everything recorded since. A tap corrects it. */
@Composable
internal fun StartedWith(start: Entry, onClick: () -> Unit) {
    val amount = (start.transaction.event as Event.OpeningBalance).amount
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = heard(Sound.OPEN, onClick))
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp)
            .testTag("started_with"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.move_started),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            formatPesos(amount),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Lines on a quieter ground, such as what happened last. Nothing is shown when there are none. */
@Composable
internal fun SheetList(title: String, any: Boolean, tag: String, content: @Composable () -> Unit) {
    if (!any) return
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(18.dp))
            .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 10.dp)
            .testTag(tag),
    ) {
        Text(title, Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.titleSmall)
        content()
    }
}

/** A lesser thing to do in a sheet: an icon with a word under it. */
@Composable
internal fun RowScope.SideAction(icon: LiveIcon, word: String, tag: String, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val color = MaterialTheme.colorScheme.primary
    Column(
        Modifier
            // Four of them share the width, the longer words with more of it.
            .weight(maxOf(8, word.length).toFloat(), fill = false)
            .clip(RoundedCornerShape(16.dp))
            .clickable(touch, null, role = Role.Button, onClick = heard(Sound.OPEN, onClick))
            .widthIn(min = 96.dp)
            .heightIn(min = 56.dp)
            .testTag(tag)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LiveIcon(icon, playedByPress(touch), color)
        Text(word, style = MaterialTheme.typography.labelMedium, color = color, textAlign = TextAlign.Center)
    }
}
