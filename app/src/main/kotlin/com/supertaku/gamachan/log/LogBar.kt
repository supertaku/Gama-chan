package com.supertaku.gamachan.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R

/**
 * "Log anything": type an entry and send it to the confirm card. The button on the left opens the full
 * form, for picking instead of typing. Enter starts a new line, for another entry.
 */
@Composable
fun LogBar(
    line: String,
    utangOnly: Boolean,
    ready: Boolean,
    onType: (String) -> Unit,
    onSend: () -> Unit,
    onForm: () -> Unit,
) {
    val focus = LocalFocusManager.current

    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
            if (utangOnly) {
                Text(
                    stringResource(R.string.log_utang),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 8.dp).testTag("log_notice"),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                // The text field has room above its box for a label; the padding lines the buttons up with it.
                FilledTonalIconButton(onForm, Modifier.padding(bottom = 4.dp).size(48.dp).testTag("add_entry")) {
                    Icon(painterResource(R.drawable.ic_add), stringResource(R.string.log_form))
                }
                OutlinedTextField(
                    value = line,
                    onValueChange = onType,
                    placeholder = { Text(stringResource(R.string.log_hint)) },
                    maxLines = 4,
                    modifier = Modifier.weight(1f).testTag("log_bar"),
                )
                FilledIconButton(
                    onClick = {
                        focus.clearFocus()
                        onSend()
                    },
                    enabled = ready && line.isNotBlank(),
                    modifier = Modifier.padding(bottom = 4.dp).size(48.dp).testTag("log_send"),
                ) {
                    Icon(painterResource(R.drawable.ic_send), stringResource(R.string.log_send))
                }
            }
        }
    }
}
