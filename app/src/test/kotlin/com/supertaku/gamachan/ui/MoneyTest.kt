package com.supertaku.gamachan.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {

    @Test
    fun pesosHaveTheirSignInFront() {
        assertEquals("₱1,250.50", formatPesos(1_250_50))
        assertEquals("₱0", formatPesos(0))
        // The real minus, not a hyphen.
        assertEquals("\u2212₱80", formatPesos(-80_00))
        assertEquals("−₱0.05", formatPesos(-5))
    }

    @Test
    fun aLongAmountIsShortenedForACalendarSquare() {
        assertEquals("80", compactPesos(80_00))
        assertEquals("81", compactPesos(80_50))
        assertEquals("950", compactPesos(-950_00))
        assertEquals("1k", compactPesos(1_000_00))
        assertEquals("1.2k", compactPesos(1_234_00))
        assertEquals("9.9k", compactPesos(9_949_00))
        assertEquals("10k", compactPesos(9_950_00))
        assertEquals("999k", compactPesos(999_499_00))
        assertEquals("1M", compactPesos(999_500_00))
        assertEquals("12M", compactPesos(12_400_000_00))
    }

    @Test
    fun aGuessIsSaidInWholePesos() {
        assertEquals(listOf("₱17,832", "₱17,833", "₱0", "−₱12"), listOf(17_832_49L, 17_832_50L, 0L, -12_30L).map(::aboutPesos))
    }

    @Test
    fun anAmountCountsInWholeCentavosOntoTheExactOne() {
        assertEquals(100_00L, counted(100_00, 200_01, 0f))
        assertEquals(150_00L, counted(100_00, 200_00, 0.5f))
        assertEquals(-50_00L, counted(0, -100_00, 0.5f))
        // Too large for a float to hold exactly.
        assertEquals(999_999_999_999_99L, counted(0, 999_999_999_999_99, 1f))
    }

    @Test
    fun hiddenAmountsAreCoveredExceptWhereTheyAreTyped() {
        amountsHidden = true
        try {
            assertEquals("₱•••", formatPesos(1_250_50))
            assertEquals("−₱•••", formatPesos(-80_00))
            assertEquals("•••", compactPesos(12_000_00))
            assertEquals("₱1,250.50", formatTypedPesos(1_250_50))
            assertEquals("1,250.50", plainAmount(1_250_50))
        } finally {
            amountsHidden = false
        }
    }
}
