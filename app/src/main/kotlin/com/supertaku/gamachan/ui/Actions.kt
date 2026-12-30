package com.supertaku.gamachan.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R

/** The full-width button under a list, which adds to it. */
@Composable
internal fun WideButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val touch = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick,
        modifier.givesWay(touch).fillMaxWidth().heightIn(min = 54.dp),
        interactionSource = touch,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 17.sp))
    }
}

/** A short list of things to do, one to be tapped. */
@Composable
internal fun Actions(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { content() } },
        confirmButton = {
            TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
internal fun Action(text: String, tag: String, onClick: () -> Unit) {
    TextButton(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag)) { Text(text) }
}
