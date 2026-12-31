package com.supertaku.gamachan.files

import android.net.Uri
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.backedUp
import com.supertaku.gamachan.data.contents
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Backup and restore through the whole app. The file picker is answered by the test. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class FilesFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val test by lazy { TestApp(compose) }
    private val documents = FakeDocuments()
    private val uri = Uri.parse("content://picked/backup")

    private fun lastBackup() = test.read { test.app.store.settings().lastBackupOn }

    private fun answerPicker() {
        compose.waitUntil(20_000) { test.app.files.toSave?.launched == true }
        compose.runOnUiThread { test.app.files.saveTo(FileKind.BACKUP, uri) }
    }

    @Test
    fun aBackupIsMadeFromTheLineOnHomeAndTheLineGoes() {
        test.app.files.documents = documents
        test.setUp()
        test.read { test.app.store.backedUp(LocalDate.now().minusDays(8)) }
        test.waitFor("backup_due")

        test.press("backup_due_open")
        test.waitFor("screen_Backup")
        test.field("password").performTextInput("correct horse")
        test.field("password_again").performTextInput("correct horse")
        // The eye shows what was typed, each box by itself.
        fun read(tag: String) = test.node(tag).fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        assertEquals("•".repeat(13), read("password"))
        test.click("password_eye")
        assertEquals("correct horse", read("password"))
        assertEquals("•".repeat(13), read("password_again"))
        test.node("password_eye").assertContentDescriptionEquals("Hide password").performClick()
        test.node("password_eye").assertContentDescriptionEquals("Show password")
        test.field("backup_save").performClick()
        answerPicker()

        test.waitFor("done_message")
        assertEquals(LocalDate.now(), lastBackup())
        test.click("close")
        test.waitFor("screen_Home")
        test.waitForGone("backup_due")
    }

    @Test
    fun aBackupIsRestoredFromTheSetupScreenOfANewPhone() {
        test.app.files.documents = documents
        // Made elsewhere: a phone with one account and its opening balance.
        documents.files[uri] = test.read { backupOfAnotherPhone() }

        test.waitFor("start_greeting")
        test.click("setup_restore")
        test.waitFor("screen_Restore")
        compose.runOnUiThread { test.app.files.opened(uri) }
        test.waitFor("password")
        test.field("password").performTextInput("correct horse")
        test.field("restore_open").performClick()
        test.waitFor("restore_replace")
        test.field("restore_replace").performClick()
        test.click("restore_confirm")

        test.waitFor("done_message")
        test.click("close")
        test.waitFor("screen_Home")
        assertEquals(1, test.book().entries.size)
    }

    private fun backupOfAnotherPhone(): ByteArray {
        val other = Room.inMemoryDatabaseBuilder(test.app, GamachanDatabase::class.java).build()
        val store = Store(other)
        store.finishSetup(
            listOf(NewAccount("Cash", AccountKind.CASH, 1_000_00, forSpending = true)),
            PaySchedule.DEFAULT,
            LocalDate.now(),
        )
        val bytes = Backup(LocalDateTime.now(), store.contents()).toBytes()
        other.close()
        return BackupFile.seal(bytes, "correct horse".toCharArray(), rounds = 1_000)
    }
}
