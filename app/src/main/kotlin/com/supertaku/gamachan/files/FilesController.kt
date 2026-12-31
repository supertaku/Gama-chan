package com.supertaku.gamachan.files

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supertaku.gamachan.GamachanApplication
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.backedUp
import com.supertaku.gamachan.data.contents
import com.supertaku.gamachan.data.replaceAll
import com.supertaku.gamachan.remind.Reminders
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

/** The screens that deal with files. They open over setup or over the app. */
enum class FilesPage { BACKUP, RESTORE, EXPORT }

/** A kind of file the app writes. */
enum class FileKind(val mime: String, private val start: String, private val extension: String) {
    BACKUP("application/octet-stream", "gamachan-backup", "gamachan"),
    CSV("text/csv", "gamachan", "csv"),
    JSON("application/json", "gamachan", "json");

    fun fileName(at: LocalDateTime): String = "$start-${at.format(FILE_TIME)}.$extension"
}

private val FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm", Locale.US)

/** Made and ready, waiting for the owner to say where it goes. [launched] is set once the picker is asked for. */
class ToSave(val kind: FileKind, val name: String, val bytes: ByteArray, val made: LocalDateTime) {
    var launched = false
}

/** What became of the last thing asked for. */
data class Outcome(@StringRes val message: Int, val problem: Boolean = false, val number: Int? = null)

/** A backup that was opened and checked, and how many entries the app has now. */
data class Found(val backup: Backup, val entriesNow: Int)

/** The shortest password a backup takes. */
const val SHORTEST_PASSWORD = 8

// Far larger than years of records.
private const val LARGEST_BACKUP = 64 * 1024 * 1024

/**
 * Backing up and restoring. It belongs to the app rather than to a screen, so that a trip to the file picker,
 * or the lock in between, loses nothing. The password and what is read from a file are only ever in memory.
 */
class FilesController(private val app: GamachanApplication) {
    var documents: Documents = PickedDocuments(app.contentResolver)
    var now: () -> LocalDateTime = LocalDateTime::now

    var page by mutableStateOf<FilesPage?>(null)
        private set

    var password by mutableStateOf("")
    var again by mutableStateOf("")

    var busy by mutableStateOf(false)
        private set
    var outcome by mutableStateOf<Outcome?>(null)
        private set
    var toSave by mutableStateOf<ToSave?>(null)
        private set

    /** The file picked for restoring, not yet opened with its password. */
    var chosen by mutableStateOf<ByteArray?>(null)
        private set
    var found by mutableStateOf<Found?>(null)
        private set

    /** Goes up with every restore, so that screens forget what they knew of the records before. */
    var restores by mutableIntStateOf(0)
        private set

    fun show(next: FilesPage) {
        if (busy) return
        clear()
        page = next
    }

    fun close() {
        // Once it says what became of it, only the tidying up may still be going on.
        if (busy && outcome == null) return
        clear()
        page = null
    }

    private fun clear() {
        password = ""
        again = ""
        outcome = null
        toSave = null
        chosen = null
        found = null
    }

    /** Makes the backup, ready to be saved. Nothing is written yet. */
    fun prepareBackup() {
        if (busy) return
        if (password.length < SHORTEST_PASSWORD) {
            outcome = Outcome(R.string.backup_password_short, problem = true, number = SHORTEST_PASSWORD)
            return
        }
        if (password != again) {
            outcome = Outcome(R.string.backup_password_differ, problem = true)
            return
        }
        val typed = password.toCharArray()
        work(failed = R.string.backup_failed) {
            try {
                val made = now()
                val bytes = Backup(made, app.store.contents()).toBytes()
                // A backup that restore would refuse is no backup.
                checkContents(app, readBackupBytes(bytes).contents)
                val sealed = BackupFile.seal(bytes, typed)
                password = ""
                again = ""
                toSave = ToSave(FileKind.BACKUP, FileKind.BACKUP.fileName(made), sealed, made)
            } catch (e: BackupException) {
                outcome = Outcome(R.string.backup_unsound, problem = true)
            } finally {
                typed.fill(' ')
            }
        }
    }

    /** Makes a file for another program, ready to be saved. It is not locked. */
    fun prepareExport(kind: FileKind) {
        if (busy || kind == FileKind.BACKUP) return
        work(failed = R.string.export_failed) {
            val made = now()
            val contents = app.store.contents()
            val bytes = if (kind == FileKind.CSV) contents.toCsv() else Backup(made, contents).toExportJson()
            toSave = ToSave(kind, kind.fileName(made), bytes, made)
        }
    }

    /** The picker's answer to where the file of this [kind] goes. Null when the owner backed out. */
    fun saveTo(kind: FileKind, uri: Uri?) {
        val waiting = toSave
        toSave = null
        if (uri == null) return
        if (waiting == null || waiting.kind != kind) {
            // The app was closed behind the picker, and what was to be written went with it.
            page = if (kind == FileKind.BACKUP) FilesPage.BACKUP else FilesPage.EXPORT
            outcome = Outcome(R.string.files_lost, problem = true)
            return
        }
        val backup = kind == FileKind.BACKUP
        work(failed = if (backup) R.string.backup_failed else R.string.export_failed) {
            documents.write(uri, waiting.bytes)
            // Only now that all of it is there. An export is no backup, so it is not dated.
            if (backup) app.store.backedUp(waiting.made.toLocalDate())
            outcome = Outcome(if (backup) R.string.backup_saved else R.string.export_saved)
        }
    }

    /** The picker's answer to which file to restore. */
    fun opened(uri: Uri?) {
        if (uri == null || busy) return
        clear()
        page = FilesPage.RESTORE
        work(failed = R.string.problem_unreadable) {
            val bytes = documents.read(uri, LARGEST_BACKUP)
            if (bytes.size > LARGEST_BACKUP) throw BackupException(BackupProblem.TOO_LARGE)
            BackupFile.inspect(bytes)
            chosen = bytes
        }
    }

    /** Opens and checks the whole of the chosen file. Still nothing is changed. */
    fun unlockBackup() {
        val file = chosen ?: return
        val typed = password.toCharArray()
        work(failed = R.string.problem_unreadable) {
            try {
                val backup = openBackup(app, file, typed)
                found = Found(backup, app.store.contents().entries)
                password = ""
            } finally {
                typed.fill(' ')
            }
        }
    }

    /** Replaces everything with the backup that was found. The owner has been asked. */
    fun replace() {
        val backup = found?.backup ?: return
        work(failed = R.string.restore_failed) {
            app.store.replaceAll(backup.contents, backedUpOn = backup.made.toLocalDate())
            restores++
            found = null
            chosen = null
            outcome = Outcome(R.string.restore_done)
            // The records are back whether or not the alarm can be set.
            runCatching { Reminders.schedule(app, app.store.snapshot()) }
        }
    }

    fun noPicker() {
        toSave = null
        outcome = Outcome(R.string.files_no_picker, problem = true)
    }

    private fun work(@StringRes failed: Int, action: () -> Unit) {
        if (busy) return
        busy = true
        outcome = null
        app.saving.launch {
            try {
                action()
            } catch (e: BackupException) {
                outcome = Outcome(e.problem.message, problem = true)
            } catch (e: Exception) {
                // The file or the database said no. Nothing is changed by a step that fails.
                outcome = Outcome(failed, problem = true)
            } finally {
                busy = false
            }
        }
    }
}
