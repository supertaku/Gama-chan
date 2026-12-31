package com.supertaku.gamachan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R

/**
 * A whole screen for typing something in. Save and any refusal sit at the bottom, within reach of a thumb.
 * [onSave] is null when there is nothing to save. With [unsaved], Close and Back ask before [onClose].
 * The content sits on one card, unless [carded] is false because it brings its own.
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
    carded: Boolean = true,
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

    // With nothing at the bottom, the content scrolls on behind the phone's own bar.
    val bar = message != null || onSave != null
    Scaffold(
        topBar = {
            PageBar(title, close)
        },
        bottomBar = {
            if (bar) Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (message != null) {
                    Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("message"))
                }
                if (onSave != null) {
                    Button(
                        onSave,
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("save"),
                        enabled = canSave,
                        // What was saved is heard, once it is.
                        sound = null,
                    ) {
                        Text(stringResource(R.string.save), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .then(
                    if (bar) {
                        Modifier.padding(innerPadding)
                    } else {
                        Modifier.padding(top = innerPadding.calculateTopPadding()).imePadding()
                    },
                )
                .verticalScroll(rememberScrollState())
                .testTag(tag)
                .padding(start = 20.dp, top = 8.dp, end = 20.dp)
                .padding(bottom = if (bar) 16.dp else 24.dp + innerPadding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (carded) {
                FloatingCard(padding = PaddingValues(20.dp), spacing = 14.dp, content = content)
            } else {
                content()
            }
        }
    }
}

/** The name of a page, and Close. It stays put, so that a long page can be closed from anywhere in it. */
@Composable
internal fun PageBar(title: String, onClose: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 20.dp, top = 12.dp, end = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        TextButton(onClose, Modifier.testTag("close"), sound = Sound.CLOSE) { Text(stringResource(R.string.close)) }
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
            TextButton(onDiscard, Modifier.testTag("discard"), sound = Sound.DELETE) { Text(stringResource(R.string.discard)) }
        },
        dismissButton = {
            TextButton(onKeep, Modifier.testTag("keep"), sound = Sound.CLOSE) { Text(stringResource(R.string.keep)) }
        },
    )
}

/** The "For spending" switch, used in setup and on the Accounts tab. */
@Composable
fun ForSpendingSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    SwitchRow(
        title = stringResource(R.string.for_spending),
        note = stringResource(R.string.for_spending_note),
        checked = checked,
        onChange = onChange,
        modifier = modifier,
    )
}

/** A yes or no, with what it means under it. The whole row turns it. */
@Composable
fun SwitchRow(
    title: String,
    note: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sounds = LocalSounds.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch) {
                // In this order the switch that turns the sounds on is heard, and the one that turns them off is not.
                onChange(it)
                sounds.play(if (it) Sound.ON else Sound.OFF)
            }
            .then(modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 14.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            if (note != null) {
                Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
