package com.supertaku.gamachan.ui

import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which bank an account is taken to be with, from its name alone. */
class BankMarkTest {

    @Test
    fun aBankIsFoundInTheNameOfAnAccount() {
        assertEquals(Bank.BPI, Bank.of("BPI"))
        assertEquals(Bank.BDO, Bank.of("bdo savings"))
        assertEquals(Bank.UNIONBANK, Bank.of("Union Bank payroll"))
        assertEquals(Bank.UNION_DIGITAL, Bank.of("UnionDigital"))
        assertEquals(Bank.GOTYME, Bank.of("Go Tyme"))
        assertEquals(Bank.MARIBANK, Bank.of("SeaBank"))
        assertEquals(Bank.MARIBANK, Bank.of("Mari Bank"))
        assertEquals(Bank.COINS_PH, Bank.of("Coins.ph"))
        assertEquals(Bank.SECURITY_BANK, Bank.of("Security Bank Gold"))
        assertEquals(Bank.LANDBANK, Bank.of("Land bank"))
        assertEquals(Bank.DISKARTECH, Bank.of("RCBC DiskarTech"))
        assertEquals(Bank.KOMO, Bank.of("Komo by EastWest"))
    }

    @Test
    fun everyBankIsKnownByEachOfItsNames() {
        Bank.entries.forEach { bank -> bank.names.forEach { assertEquals(it, bank, Bank.of(it)) } }
    }

    /** Names and amounts are written in white on it. */
    @Test
    fun whiteIsReadableOnEveryBanksColor() {
        Bank.entries.forEach { bank ->
            val contrast = 1.05f / (bank.leather.luminance() + 0.05f)
            assertTrue("$bank $contrast", contrast >= 4.5f)
        }
    }

    @Test
    fun otherNamesAreNoBank() {
        listOf("Cash", "Coins", "Travel funds", "Unopened", "Citizens", "Grabe", "").forEach {
            assertEquals(it, null, Bank.of(it))
        }
    }

    @Test
    fun initialsStandInForAMark() {
        assertEquals("C", initials("Cash"))
        assertEquals("PB", initials("philtrust bank savings"))
        assertEquals("", initials(" "))
    }
}
