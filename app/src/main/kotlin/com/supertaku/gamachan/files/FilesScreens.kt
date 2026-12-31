package com.supertaku.gamachan.files

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.Button
import com.supertaku.gamachan.ui.FilledTonalButton
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.playedByPress
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MADE = DateTimeFormatter.ofPattern("MMM d, yyyy, HH:mm", Locale.ENGLISH)
private val DAY = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

/** "Jan 8, 2027, 14:05". */
internal fun backupTime(made: LocalDateTime): String = made.format(MADE)

/** "Last backup: Jan 8, 2027", or never. */
@Composable
internal fun lastBackupText(on: LocalDate?): String =
    if (on == null) stringResource(R.string.last_backup_never) else stringResource(R.string.last_backup, on.format(DAY))

/**
 * The open files screen. [onChooseSave] asks the picker where to put a file, and [onChooseOpen] which one to
 * read.
 */
@Composable
fun FilesScreen(
    files: FilesController,
    lastBackupOn: LocalDate?,
    onChooseSave: (ToSave) -> Unit,
    onChooseOpen: () -> Unit,
) {
    val waiting = files.toSave
    LaunchedEffect(waiting) {
        if (waiting != null && !waiting.launched) {
            waiting.launched = true
            onChooseSave(waiting)
        }
    }
    when (files.page) {
        FilesPage.BACKUP -> BackupScreen(files, lastBackupOn)
        FilesPage.RESTORE -> RestoreScreen(files, onChooseOpen)
        FilesPage.EXPORT -> ExportScreen(files)
        null -> {}
    }
}

@Composable
private fun FilesForm(
    files: FilesController,
    title: Int,
    tag: String,
    content: @Composable () -> Unit,
) {
    val outcome = files.outcome
    val said = outcome?.let {
        if (it.number == null) stringResource(it.message) else stringResource(it.message, it.number)
    }
    FormScreen(
        title = stringResource(title),
        tag = tag,
        message = said.takeIf { outcome?.problem == true },
        onClose = files::close,
        onSave = null,
    ) {
        content()
        if (files.busy) Text(stringResource(R.string.files_working), Modifier.testTag("working"))
        if (said != null && outcome?.problem == false) {
            Text(said, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("done_message"))
        }
    }
}

@Composable
private fun PasswordField(value: String, label: Int, tag: String, last: Boolean, onChange: (String) -> Unit) {
    // Hidden again each time the page opens.
    var shown by remember { mutableStateOf(false) }
    val sounds = LocalSounds.current
    val eye = remember { MutableInteractionSource() }
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(128)) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(
                {
                    sounds.play(Sound.EYE)
                    shown = !shown
                },
                Modifier.size(48.dp).testTag("${tag}_eye"),
                interactionSource = eye,
            ) {
                LiveIcon(
                    if (shown) LiveIcons.Eye else LiveIcons.EyeShut,
                    playedByPress(eye),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    description = stringResource(if (shown) R.string.password_hide else R.string.password_show),
                )
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            autoCorrectEnabled = false,
            imeAction = if (last) ImeAction.Done else ImeAction.Next,
        ),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

@Composable
private fun BackupScreen(files: FilesController, lastBackupOn: LocalDate?) {
    FilesForm(files, R.string.backup_title, "screen_Backup") {
        Text(stringResource(R.string.backup_intro))
        Text(stringResource(R.string.backup_forgotten), fontWeight = FontWeight.Bold)
        Text(
            lastBackupText(lastBackupOn),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("last_backup"),
        )
        PasswordField(files.password, R.string.backup_password, "password", last = false) { files.password = it }
        PasswordField(files.again, R.string.backup_password_again, "password_again", last = true) { files.again = it }
        Text(
            stringResource(R.string.backup_password_note, SHORTEST_PASSWORD),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            files::prepareBackup,
            Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("backup_save"),
            enabled = !files.busy,
        ) { Text(stringResource(R.string.backup_save)) }
    }
}

@Composable
private fun ExportScreen(files: FilesController) {
    FilesForm(files, R.string.export_title, "screen_Export") {
        Text(stringResource(R.string.export_warning), fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.export_csv_note))
        FilledTonalButton(
            { files.prepareExport(FileKind.CSV) },
            Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("export_csv"),
            enabled = !files.busy,
        ) { Text(stringResource(R.string.export_csv)) }
        Text(stringResource(R.string.export_json_note))
        FilledTonalButton(
            { files.prepareExport(FileKind.JSON) },
            Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("export_json"),
            enabled = !files.busy,
        ) { Text(stringResource(R.string.export_json)) }
        Text(stringResource(R.string.export_no_restore), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun RestoreScreen(files: FilesController, onChooseOpen: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    FilesForm(files, R.string.restore_title, "screen_Restore") {
        Text(stringResource(R.string.restore_intro))
        FilledTonalButton(
            onChooseOpen,
            Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("restore_choose"),
            enabled = !files.busy,
        ) { Text(stringResource(R.string.restore_choose)) }

        val found = files.found
        if (found != null) {
            val entries = found.backup.contents.entries
            Text(
                stringResource(R.string.restore_found, backupTime(found.backup.made)),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.testTag("restore_found"),
            )
            Text(
                pluralStringResource(R.plurals.restore_entries, entries, entries),
                modifier = Modifier.testTag("restore_entries"),
            )
            Text(pluralStringResource(R.plurals.restore_now, found.entriesNow, found.entriesNow))
            Button(
                { asking = true },
                Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("restore_replace"),
                enabled = !files.busy,
            ) { Text(stringResource(R.string.restore_replace)) }
        } else if (files.chosen != null) {
            PasswordField(files.password, R.string.restore_password, "password", last = true) { files.password = it }
            Button(
                files::unlockBackup,
                Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("restore_open"),
                enabled = !files.busy && files.password.isNotEmpty(),
            ) { Text(stringResource(R.string.restore_open)) }
        }
    }

    val found = files.found
    if (asking && found != null) {
        val entries = found.backup.contents.entries
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.restore_confirm_text,
                        backupTime(found.backup.made),
                        pluralStringResource(R.plurals.entries, entries, entries),
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    {
                        asking = false
                        files.replace()
                    },
                    Modifier.testTag("restore_confirm"),
                ) { Text(stringResource(R.string.restore_replace)) }
            },
            dismissButton = {
                TextButton({ asking = false }, Modifier.testTag("restore_keep")) {
                    Text(stringResource(R.string.restore_keep))
                }
            },
        )
    }
}
