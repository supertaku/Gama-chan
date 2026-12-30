package com.supertaku.gamachan.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A backup older than this many days is called old. */
private const val BACKUP_EVERY = 7L

/**
 * Whether Home says it is time to back up: the last good backup is more than a week old, or there is none
 * and records started more than a week ago.
 */
fun Book.backupDue(today: LocalDate): Boolean {
    val last = settings.lastBackupOn ?: settings.recordsSince ?: return false
    return ChronoUnit.DAYS.between(last, today) > BACKUP_EVERY
}

/** One quiet line, with no card around it. */
@Composable
fun BackupLine(never: Boolean, onBackUp: () -> Unit, modifier: Modifier = Modifier) {
    FlowRow(
        modifier.fillMaxWidth().padding(horizontal = 4.dp).testTag("backup_due"),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            stringResource(if (never) R.string.backup_due_never else R.string.backup_due),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
        TextButton(onBackUp, Modifier.heightIn(min = 48.dp).testTag("backup_due_open")) {
            Text(stringResource(R.string.backup_title))
        }
    }
}
