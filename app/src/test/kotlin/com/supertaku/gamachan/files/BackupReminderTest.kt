package com.supertaku.gamachan.files

import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Settings
import com.supertaku.gamachan.engine.Ledger
import com.supertaku.gamachan.engine.PaySchedule
import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupReminderTest {

    private val today = LocalDate.of(2026, 12, 30)

    private fun book(recordsSince: LocalDate?, lastBackupOn: LocalDate?) = Book(
        accounts = emptyList(),
        entries = emptyList(),
        ledger = Ledger(),
        settings = Settings(
            PaySchedule.DEFAULT,
            500_00,
            recordsSince = recordsSince,
            setupFinished = true,
            lastBackupOn = lastBackupOn,
        ),
    )

    @Test
    fun aBackupIsDueOnceTheLastIsOlderThanAWeek() {
        val long = today.minusDays(100)
        assertFalse(book(long, today).backupDue(today))
        assertFalse(book(long, today.minusDays(7)).backupDue(today))
        assertTrue(book(long, today.minusDays(8)).backupDue(today))
    }

    @Test
    fun withNoneYetItWaitsAWeekFromTheStartOfRecords() {
        assertFalse(book(today, null).backupDue(today))
        assertFalse(book(today.minusDays(7), null).backupDue(today))
        assertTrue(book(today.minusDays(8), null).backupDue(today))
        assertFalse(book(null, null).backupDue(today))
    }

    @Test
    fun aPhoneClockPutBackDoesNotMakeItDue() {
        assertFalse(book(today, today.plusDays(30)).backupDue(today))
    }
}
