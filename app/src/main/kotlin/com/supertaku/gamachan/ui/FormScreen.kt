package com.supertaku.gamachan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R

/**
 * A whole screen for typing something in. Save and any refusal sit at the bottom, within reach of a thumb.
 * [onSave] is null when there is nothing to save. With [unsaved], Close and Back ask before [onClose].
 */
@Composable
fun FormScreen(
    title: String,
    tag: String,
    message: String?,
    onClose: () -> Unit,
    onSave: (() -> Unit)?,
    unsaved: Boolean = false,
    canSave: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    val close = { if (unsaved) asking = true else onClose() }
    BackHandler(onBack = close)
    if (asking) {
        DiscardDialog(
            onDiscard = {
                asking = false
                onClose()
            },
            onKeep = { asking = false },
        )
    }

    Scaffold(
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    if (message != null) {
                        Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("message"))
                    }
                    if (onSave != null) {
                        Button(
                            onSave,
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save"),
                            enabled = canSave,
                        ) {
                            Text(stringResource(R.string.save))
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .testTag(tag)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                TextButton(close, Modifier.testTag("close")) { Text(stringResource(R.string.close)) }
            }
            content()
        }
    }
}

/** Asked before anything typed and not saved is lost. */
@Composable
fun DiscardDialog(onDiscard: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(R.string.discard_title)) },
        text = { Text(stringResource(R.string.discard_text)) },
        confirmButton = {
            TextButton(onDiscard, Modifier.testTag("discard")) { Text(stringResource(R.string.discard)) }
        },
        dismissButton = {
            TextButton(onKeep, Modifier.testTag("keep")) { Text(stringResource(R.string.keep)) }
        },
    )
}

/** A labelled row of chips to pick one from. [selected] is null until the owner picks. */
@Composable
fun <T> Choice(
    label: String?,
    options: List<T>,
    selected: T?,
    name: @Composable (T) -> String,
    tag: (T) -> String,
    onPick: (T) -> Unit,
) {
    Column {
        if (label != null) Text(label, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onPick(option) },
                    label = { Text(name(option)) },
                    modifier = Modifier.testTag(tag(option)),
                )
            }
        }
    }
}

/** The "For spending" switch, used in setup and on the Accounts tab. */
@Composable
fun ForSpendingSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .then(modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.for_spending))
            Text(
                stringResource(R.string.for_spending_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
