package com.supertaku.gamachan.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {

    @Test
    fun pesosHaveTheirSignInFront() {
        assertEquals("₱1,250.50", formatPesos(1_250_50))
        assertEquals("₱0.00", formatPesos(0))
        // The real minus, not a hyphen.
        assertEquals("\u2212₱80.00", formatPesos(-80_00))
        assertEquals("−₱0.05", formatPesos(-5))
    }

    @Test
    fun anAmountCountsInWholeCentavosOntoTheExactOne() {
        assertEquals(100_00L, counted(100_00, 200_01, 0f))
        assertEquals(150_00L, counted(100_00, 200_00, 0.5f))
        assertEquals(-50_00L, counted(0, -100_00, 0.5f))
        // Too large for a float to hold exactly.
        assertEquals(999_999_999_999_99L, counted(0, 999_999_999_999_99, 1f))
    }
}
