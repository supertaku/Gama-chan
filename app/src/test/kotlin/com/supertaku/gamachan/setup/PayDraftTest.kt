package com.supertaku.gamachan.setup

import com.supertaku.gamachan.engine.PaySchedule
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PayDraftTest {

    @Test
    fun readsAmountsAsCentavos() {
        val good = mapOf(
            "" to 0L,
            "0" to 0L,
            "250" to 250_00L,
            "1,250.50" to 1_250_50L,
            "1250.5" to 1_250_50L,
            ".05" to 5L,
            "20." to 20_00L,
            " 0.10 " to 10L,
            "₱250" to 250_00L,
            "₱ 1,250.50" to 1_250_50L,
            "999999999999.99" to 999_999_999_999_99L,
        )
        good.forEach { (typed, centavos) -> assertEquals(typed, centavos, parseCentavos(typed)) }

        listOf(".", "₱", "-5", "1.234", "12,50", "1,2500", "abc", "1.2.3", "1000000000000").forEach {
            assertNull(it, parseCentavos(it))
        }
    }

    @Test
    fun makesEachPaySchedule() {
        assertEquals(PaySchedule.DEFAULT, PayDraft().paySchedule())
        assertEquals(PaySchedule.Monthly(setOf(5, 20)), PayDraft(monthDays = setOf(5, 20)).paySchedule())
        assertEquals(
            PaySchedule.Weekly(DayOfWeek.MONDAY),
            PayDraft(pay = PayChoice.WEEKLY, weekday = DayOfWeek.MONDAY).paySchedule(),
        )
        assertEquals(PaySchedule.Irregular(emptySet()), PayDraft(pay = PayChoice.IRREGULAR).paySchedule())
    }
}
