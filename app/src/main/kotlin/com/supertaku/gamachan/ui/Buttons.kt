package com.supertaku.gamachan.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button as PlainButton
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem as PlainDropdownMenuItem
import androidx.compose.material3.FilledTonalButton as PlainFilledTonalButton
import androidx.compose.material3.TextButton as PlainTextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

// Material's buttons with a sound. Every button of the app is one of these, so none is silent by accident.

/** [action] with [sound] before it. Null is for a button that is heard another way, such as Save by what it saves. */
@Composable
fun heard(sound: Sound?, action: () -> Unit): () -> Unit {
    if (sound == null) return action
    val sounds = LocalSounds.current
    return {
        sounds.play(sound)
        action()
    }
}

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    interactionSource: MutableInteractionSource? = null,
    sound: Sound? = Sound.OPEN,
    content: @Composable RowScope.() -> Unit,
) = PlainButton(
    heard(sound, onClick),
    modifier,
    enabled = enabled,
    colors = colors,
    interactionSource = interactionSource,
    content = content,
)

@Composable
fun FilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    sound: Sound? = Sound.OPEN,
    content: @Composable RowScope.() -> Unit,
) = PlainFilledTonalButton(
    heard(sound, onClick),
    modifier,
    enabled = enabled,
    interactionSource = interactionSource,
    content = content,
)

@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    sound: Sound? = Sound.CHOOSE,
    content: @Composable RowScope.() -> Unit,
) = PlainTextButton(heard(sound, onClick), modifier, enabled = enabled, colors = colors, content = content)

@Composable
fun DropdownMenuItem(text: @Composable () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier) =
    PlainDropdownMenuItem(text = text, onClick = heard(Sound.CHOOSE, onClick), modifier = modifier)
