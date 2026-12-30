package com.supertaku.gamachan.files

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The locked file itself: every way it can be wrong has its own answer, and none of them opens it. */
class BackupFileTest {

    private val data = "everything recorded".toByteArray()

    // Few rounds, so that the test is quick. A file says how many it used.
    private fun seal(password: String = "correct horse") =
        BackupFile.seal(data, password.toCharArray(), rounds = 1_000)

    private fun problem(file: ByteArray, password: String = "correct horse"): BackupProblem =
        assertThrows(BackupException::class.java) { BackupFile.open(file, password.toCharArray()) }.problem

    private fun ByteArray.changed(at: Int, to: Int = this[at].toInt() xor 1): ByteArray =
        copyOf().also { it[at] = to.toByte() }

    @Test
    fun whatIsSealedOpensWithThePassword() {
        assertArrayEquals(data, BackupFile.open(seal(), "correct horse".toCharArray()))
        // With the rounds a real file uses, and letters beyond English.
        val real = BackupFile.seal(data, "señorita-palaka".toCharArray())
        assertArrayEquals(data, BackupFile.open(real, "señorita-palaka".toCharArray()))
        assertTrue(BackupFile.ROUNDS >= 600_000)
    }

    @Test
    fun theHeaderSaysWhatItIs() {
        val file = seal()
        assertEquals("GAMACHAN", String(file, 0, 8, Charsets.US_ASCII))
        assertEquals(BackupFile.VERSION, file[8].toInt())
        // 45 bytes of header, the data with its tag of 16, and a hash of 32.
        assertEquals(45 + data.size + 16 + 32, file.size)
    }

    @Test
    fun noTwoFilesAreAlikeAndNeitherShowsAnything() {
        val first = seal()
        val second = seal()

        assertFalse(first.copyOfRange(13, 29).contentEquals(second.copyOfRange(13, 29)))
        assertFalse(first.copyOfRange(29, 41).contentEquals(second.copyOfRange(29, 41)))
        val text = String(first, Charsets.ISO_8859_1)
        assertFalse(text.contains("everything recorded"))
        assertFalse(text.contains("correct horse"))
    }

    @Test
    fun aWrongPasswordIsToldApartFromADamagedFile() {
        assertEquals(BackupProblem.WRONG_PASSWORD, problem(seal(), "correct horsf"))
        assertEquals(BackupProblem.WRONG_PASSWORD, problem(seal(), ""))
    }

    @Test
    fun aFileCutShortAnywhereSaysSo() {
        val file = seal()
        for (length in 0 until file.size) {
            assertEquals("Cut to $length", BackupProblem.CUT_OFF, problem(file.copyOf(length)))
        }
    }

    @Test
    fun aChangedByteNeverOpensAndIsNotCalledAWrongPassword() {
        val file = seal()
        for (at in file.indices) {
            val found = problem(file.changed(at))
            assertTrue("Byte $at gave $found", found != BackupProblem.WRONG_PASSWORD)
        }
        // Inside the locked data, and in what was added after it.
        assertEquals(BackupProblem.DAMAGED, problem(file.changed(50)))
        assertEquals(BackupProblem.DAMAGED, problem(file.changed(file.size - 1)))
        assertEquals(BackupProblem.DAMAGED, problem(file + 0))
    }

    @Test
    fun anotherSortOfFileIsNotABackup() {
        assertEquals(BackupProblem.NOT_A_BACKUP, problem("Date,Amount\n".toByteArray()))
        assertEquals(BackupProblem.NOT_A_BACKUP, problem(ByteArray(500)))
    }

    @Test
    fun aNewerVersionIsNamedAsSuch() {
        assertEquals(BackupProblem.NEWER, problem(seal().changed(8, BackupFile.VERSION + 1)))
        // Even when nothing else about it is as expected.
        assertEquals(BackupProblem.NEWER, problem("GAMACHAN".toByteArray() + byteArrayOf(9, 1, 2, 3)))
    }
}
