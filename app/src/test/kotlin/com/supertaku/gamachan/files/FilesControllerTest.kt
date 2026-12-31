package com.supertaku.gamachan.files

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.GamachanApplication
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.count
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Files kept in memory, that can be told to fail as a full disk would. */
class FakeDocuments : Documents {
    val files = mutableMapOf<Uri, ByteArray>()
    var full = false

    override fun write(uri: Uri, bytes: ByteArray) {
        if (full) {
            files[uri] = bytes.copyOf(bytes.size / 2)
            throw IOException("No space left")
        }
        files[uri] = bytes
    }

    override fun read(uri: Uri, most: Int): ByteArray = files[uri] ?: throw IOException("No such file")
}

@RunWith(RobolectricTestRunner::class)
class FilesControllerTest {

    private val app = ApplicationProvider.getApplicationContext<GamachanApplication>()
    private val files get() = app.files
    private val documents = FakeDocuments()
    private val uri = Uri.parse("content://picked/backup")
    private val made = LocalDateTime.of(2026, 12, 30, 14, 5)

    private fun <T> read(block: () -> T): T = runBlocking(Dispatchers.IO) { block() }

    private fun lastBackup() = read { app.store.settings().lastBackupOn }

    private fun entries() = read { app.store.snapshot().entries.size }

    private fun waitForWork() {
        val end = System.currentTimeMillis() + 20_000
        while (files.busy) {
            check(System.currentTimeMillis() < end) { "Still working" }
            Thread.sleep(10)
        }
    }

    @Before
    fun setUp() {
        read {
            app.store.finishSetup(
                listOf(NewAccount("Cash", AccountKind.CASH, 1_000_00, forSpending = true)),
                PaySchedule.DEFAULT,
                LocalDate.of(2026, 12, 30),
            )
        }
        files.documents = documents
        files.now = { made }
    }

    private fun prepare(password: String = "correct horse") {
        files.show(FilesPage.BACKUP)
        files.password = password
        files.again = password
        files.prepareBackup()
        waitForWork()
    }

    @Test
    fun aBackupIsDatedOnlyOnceItIsFullyWritten() {
        prepare()
        assertEquals("gamachan-backup-2026-12-30-1405.gamachan", files.toSave?.name)
        // Ready, but not saved anywhere yet. The password is already forgotten.
        assertNull(lastBackup())
        assertEquals("", files.password)

        files.saveTo(FileKind.BACKUP, uri)
        waitForWork()

        assertEquals(made.toLocalDate(), lastBackup())
        assertEquals(R.string.backup_saved, files.outcome?.message)
    }

    @Test
    fun aHalfWrittenOrCancelledBackupIsNotDated() {
        prepare()
        files.saveTo(FileKind.BACKUP, null)
        assertNull(files.toSave)
        assertNull(lastBackup())

        prepare()
        documents.full = true
        files.saveTo(FileKind.BACKUP, uri)
        waitForWork()

        assertNull(lastBackup())
        assertEquals(R.string.backup_failed, files.outcome?.message)
    }

    @Test
    fun anExportIsNotCountedAsABackup() {
        for (kind in listOf(FileKind.CSV, FileKind.JSON)) {
            files.show(FilesPage.EXPORT)
            files.prepareExport(kind)
            waitForWork()
            assertEquals(kind, files.toSave?.kind)

            files.saveTo(kind, uri)
            waitForWork()

            assertEquals(R.string.export_saved, files.outcome?.message)
            assertNull(lastBackup())
        }
    }

    @Test
    fun anAnswerWithNothingWaitingWritesNothing() {
        // As after the app was closed behind the picker.
        files.saveTo(FileKind.BACKUP, uri)
        waitForWork()

        assertEquals(emptyMap<Uri, ByteArray>(), documents.files)
        assertEquals(R.string.files_lost, files.outcome?.message)
        assertEquals(FilesPage.BACKUP, files.page)
    }

    @Test
    fun aShortOrMistypedPasswordMakesNoFile() {
        prepare("seven77")
        assertEquals(R.string.backup_password_short, files.outcome?.message)
        assertNull(files.toSave)

        files.password = "correct horse"
        files.again = "correct horsf"
        files.prepareBackup()
        assertEquals(R.string.backup_password_differ, files.outcome?.message)
        assertNull(files.toSave)
    }

    @Test
    fun restoreAsksForThePasswordAndAConfirmationBeforeItChangesAnything() {
        prepare()
        files.saveTo(FileKind.BACKUP, uri)
        waitForWork()
        val then = entries()
        read {
            val store = app.store
            val cash = store.ledger().transactions.first().event as com.supertaku.gamachan.engine.Event.OpeningBalance
            store.count(mapOf(cash.account.id to 5_00L))
        }
        assertEquals(then + 1, entries())

        files.opened(uri)
        waitForWork()
        assertNull(files.found)

        files.password = "wrong password"
        files.unlockBackup()
        waitForWork()
        assertEquals(R.string.problem_password, files.outcome?.message)
        assertNull(files.found)
        assertEquals(then + 1, entries())

        files.password = "correct horse"
        files.unlockBackup()
        waitForWork()
        assertEquals(made, files.found?.backup?.made)
        assertEquals(then, files.found?.backup?.contents?.entries)
        assertEquals(then + 1, files.found?.entriesNow)
        // Still nothing is changed.
        assertEquals(then + 1, entries())

        val restores = files.restores
        files.replace()
        waitForWork()

        assertEquals(then, entries())
        assertEquals(restores + 1, files.restores)
        assertEquals(R.string.restore_done, files.outcome?.message)
        assertEquals(made.toLocalDate(), lastBackup())
    }

    @Test
    fun aDamagedFileIsRefusedBeforeThePasswordIsAsked() {
        documents.files[uri] = "not a backup".toByteArray()
        files.opened(uri)
        waitForWork()

        assertEquals(R.string.problem_not_a_backup, files.outcome?.message)
        assertNull(files.chosen)
    }

    @Test
    fun aPickedFileHoldsExactlyWhatWasWritten() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val picked = PickedDocuments(context.contentResolver)
        // An older and longer file is emptied, not written over in part.
        val file = File(context.cacheDir, "picked").apply { writeBytes(ByteArray(100) { 7 }) }
        val bytes = byteArrayOf(1, 2, 3)

        picked.write(Uri.fromFile(file), bytes)

        assertArrayEquals(bytes, file.readBytes())
        assertArrayEquals(bytes, picked.read(Uri.fromFile(file), 10))
        assertEquals(3, picked.read(Uri.fromFile(file), 2).size)
    }
}
