package com.supertaku.gamachan.log

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.engine.AccountKind
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LineReaderTest {

    private fun read(line: String) = readLine(line, ACCOUNTS, TODAY)

    private fun amounts(line: String) = read(line).amounts.map { it.centavos }

    private fun names(line: String) = read(line).accounts.map { it.account.name }

    @Test
    fun amountsAsTheSpecWritesThem() {
        assertEquals(listOf(250_00L), amounts("250"))
        assertEquals(listOf(1_250_50L), amounts("1,250.50"))
        assertEquals(listOf(250_00L), amounts("P250"))
        assertEquals(listOf(30_000_00L), amounts("30k"))
        assertEquals(listOf(1_500_00L), amounts("1.5k"))
        assertEquals(listOf(250_00L), amounts("₱250"))
        assertEquals(listOf(250_00L), amounts("P 250"))
        assertEquals(listOf(250_00L), amounts("₱ 250"))
        assertEquals(listOf(1_250_50L), amounts("₱1,250.50"))
        assertEquals(listOf(1_250_00L), amounts("P1,250."))
        assertEquals(listOf(2_000_00L), amounts("load 2K"))
    }

    @Test
    fun theAmountCanComeFirstOrLast() {
        for (line in listOf("80 coffee", "coffee 80")) {
            assertEquals(listOf(80_00L), amounts(line))
            assertEquals("coffee", read(line).note)
        }
    }

    @Test
    fun aNumberInsideAWordIsNotAnAmount() {
        assertEquals(listOf(85_00L), amounts("7-eleven 85"))
        assertEquals("7-eleven", read("7-eleven 85").note)
        assertEquals(listOf(60_00L), amounts("1.5L coke 3-in-1 at 3pm 60"))
        assertEquals(emptyList<Long>(), amounts("load 24/7"))
    }

    @Test
    fun noNumberOrSeveralAreLeftForTheOwner() {
        assertEquals(emptyList<Long>(), amounts("coffee"))

        val two = read("2 coffee 160")
        assertEquals(listOf(2_00L, 160_00L), two.amounts.map { it.centavos })
        // Neither is taken out of the note until the owner says which it is.
        assertEquals("2 coffee 160", two.note)
        assertEquals("2 coffee", two.amounts[1].note)

        assertEquals(listOf(80_00L, 50_00L), amounts("coffee 80, bread 50"))
        assertEquals(listOf(12_00L, 50_00L), amounts("12,50"))
    }

    @Test
    fun commasWithoutSpacesStillPartWords() {
        assertEquals(listOf(100_00L), amounts("coffee,100"))
        assertEquals(listOf(1_250_00L), amounts("grocery 1,250"))
    }

    @Test
    fun todayYesterdayAndTheTagalogWords() {
        assertEquals(TODAY, read("today coffee 80").date)
        assertEquals(TODAY, read("kanina kape 80").date)
        assertEquals(TODAY.minusDays(1), read("coffee 80 yesterday").date)
        assertEquals(TODAY.minusDays(1), read("kahapon kape 80").date)
        assertNull(read("coffee 80").date)
        assertEquals("kape", read("kahapon kape 80").note)
    }

    @Test
    fun aWeekdayIsTheLatestOneAndNeverAhead() {
        // TODAY is a Wednesday.
        assertEquals(TODAY, read("Wednesday 80").date)
        assertEquals(LocalDate.of(2026, 12, 28), read("on Monday lunch 80").date)
        assertEquals(LocalDate.of(2026, 12, 24), read("last Thursday 80").date)
        assertEquals(LocalDate.of(2026, 12, 26), read("sabado 80").date)
        assertEquals("lunch", read("on Monday lunch 80").note)
    }

    @Test
    fun aMonthAndDayIsTheLatestOneAndNeverAhead() {
        assertEquals(LocalDate.of(2026, 9, 5), read("Sep 5 lunch 80").date)
        assertEquals(LocalDate.of(2026, 9, 5), read("lunch 80 September 5th").date)
        assertEquals(LocalDate.of(2025, 12, 31), read("Dec 31 lunch 80").date)
        assertEquals(LocalDate.of(2024, 2, 29), read("Feb 29 lunch 80").date)
        assertEquals(listOf(80_00L), amounts("Sep 5 lunch 80"))
        assertEquals("lunch", read("Sep 5 lunch 80").note)
    }

    @Test
    fun mayWithoutADayIsOnlyAWord() {
        val line = read("may 100 sukli")
        assertNull(line.date)
        assertEquals(listOf(100_00L), line.amounts.map { it.centavos })
    }

    @Test
    fun theActions() {
        fun action(line: String) = read(line).action
        assertEquals(Action.SPENT, action("spent 80 coffee"))
        for (word in listOf("salary", "sweldo", "received")) assertEquals(Action.INCOME, action("$word 15000"))
        for (word in listOf("transfer", "lipat")) assertEquals(Action.TRANSFER, action("$word 500"))
        for (word in listOf("paid", "bayad")) assertEquals(Action.PAID, action("$word 500"))
        assertNull(action("coffee 80"))
        // The action is not part of the note.
        assertEquals("coffee", read("spent 80 coffee").note)
        assertEquals("kuryente", read("bayad sa kuryente 500").note)
    }

    @Test
    fun loanWordsSayWhichWayTheyGo() {
        val expected = mapOf(
            "lent Ben 500" to Action.LEND,
            "pahiram kay Ana 500" to Action.LEND,
            "nagpahiram ako 200 sa kanya" to Action.LEND,
            "nag-pahiram 200" to Action.LEND,
            "borrowed 1k from Ben" to Action.BORROW,
            "umutang ako ng 500" to Action.BORROW,
            "bayad utang 500" to Action.REPAY,
            "repaid Ana 200" to Action.REPAY,
            "Ben repaid me 200" to Action.COLLECT,
            "collected 300" to Action.COLLECT,
        )
        for ((line, action) in expected) assertEquals(line, action, read(line).action)
    }

    @Test
    fun anUnclearDirectionIsLeftToTheOwner() {
        val lines = listOf(
            "utang kay Ben 200",
            "hiram 50",
            "may utang sakin si Ben 100",
            "Ben borrowed 500",
            "Ben lent me 500",
            "pinahiram ako ni Ben 500",
            "nagpahiram si Ben 500",
            "lent 500 from Ben",
            "borrowed 500 to Ben",
        )
        for (line in lines) assertEquals(line, Action.LOAN, read(line).action)
    }

    @Test
    fun theNameOnALoanLineIsReadAndLeavesTheNote() {
        val line = read("lent Ben 500 for load")
        assertEquals(NamedPerson("Ben"), line.person)
        assertEquals("load", line.note)

        assertEquals(NamedPerson("Tita Rose"), read("lent 500 kay tita Rose").person)
        for (unnamed in listOf("lent 500", "umutang ako ng 500", "nagpahiram ako 200 sa kanya")) {
            assertNull(unnamed, read(unnamed).person)
            assertEquals(unnamed, "", read(unnamed).note)
        }
    }

    @Test
    fun aSavedPersonIsFoundWithWhoDidIt() {
        val accounts = ACCOUNTS + AccountRow(30, AccountKind.OWES_ME, "Ben Cruz")
        fun read(line: String) = readLine(line, accounts, TODAY)

        for (line in listOf("Ben Cruz paid 500", "binayaran ako ni Ben Cruz 500", "nagbayad si Ben Cruz 500")) {
            assertEquals(line, NamedPerson("Ben Cruz", 30), read(line).person)
            assertTrue(line, read(line).theyActed)
        }
        for (line in listOf("paid Ben Cruz 500", "binayaran ko si Ben Cruz 500")) {
            assertEquals(line, NamedPerson("Ben Cruz", 30), read(line).person)
            assertFalse(line, read(line).theyActed)
        }
        assertEquals(Action.COLLECT, read("Ben Cruz paid back 500").action)
        assertEquals(Action.REPAY, read("paid back Ben Cruz 500").action)
    }

    @Test
    fun payingACardDebtByNameIsACardPayment() {
        assertEquals(Action.PAID, read("bayad utang Visa 500").action)
    }

    @Test
    fun aSalaryBeingPaidOutIsNotIncome() {
        assertEquals(Action.PAID, read("bayad sweldo ng kasambahay 5000").action)
        assertEquals(Action.INCOME, read("received salary 15000").action)
        assertEquals("", read("received salary 15000").note)
    }

    @Test
    fun theLongestAccountNameWins() {
        assertEquals(listOf("MariBank Credit"), names("MariBank Credit 500"))
        assertEquals(listOf("MariBank"), names("MariBank 500"))
        assertEquals(listOf("MariBank Credit", "MariBank"), names("bayad maribank credit 500 from maribank"))
        assertEquals(listOf("GCash"), names("gcash load 100"))
        assertEquals(listOf("Cash"), names("cash load 100"))
        assertEquals("load", read("gcash load 100").note)
    }

    @Test
    fun aNumberInAnAccountNameIsNotTheAmount() {
        val accounts = ACCOUNTS + AccountRow(30, AccountKind.BANK, "BPI 2")
        val line = readLine("BPI 2 lunch 80", accounts, TODAY)

        assertEquals(listOf("BPI 2"), line.accounts.map { it.account.name })
        assertEquals(listOf(80_00L), line.amounts.map { it.centavos })
    }

    @Test
    fun wordsBesideAnAccountSayTheSideAndLeaveTheNote() {
        val line = read("lipat 500 galing sa BDO papunta sa GCash")

        assertEquals(listOf(Side.FROM, Side.TO), line.accounts.map { it.side })
        assertEquals("", line.note)
        // Elsewhere the same words stay.
        assertEquals("grab to office", read("grab to office 120 using GCash").note)
    }

    @Test
    fun aCategoryNameCountsAndStaysInTheNote() {
        val line = read("food 250")

        assertEquals(listOf("Food"), line.categories.map { it.category.name })
        assertEquals("food", line.note)
    }

    @Test
    fun severalEntriesByLineOrSemicolon() {
        val lines = readLines("coffee 80; bread 50\n\n jeep 15 ;", ACCOUNTS, TODAY)

        assertEquals(listOf("coffee", "bread", "jeep"), lines.map { it.note })
    }

    @Test
    fun mixedTagalogAndEnglish() {
        val line = read("kahapon bayad ng lunch with officemates P1,250 gamit GCash")

        assertEquals(TODAY.minusDays(1), line.date)
        assertEquals(Action.PAID, line.action)
        assertEquals(listOf(1_250_00L), line.amounts.map { it.centavos })
        assertEquals(listOf("GCash"), line.accounts.map { it.account.name })
        assertEquals("lunch with officemates", line.note)
    }

    @Test
    fun pesosAfterTheNumberLeavesWithIt() {
        assertEquals("kape", read("80 pesos kape").note)
    }

    @Test
    fun cashOutIsAWithdrawalButItsFeeIsNot() {
        assertEquals(Action.WITHDRAW, read("cash out 500 gcash").action)
        assertEquals(listOf("GCash"), names("cash out 500 gcash"))

        assertNotEquals(Action.WITHDRAW, read("cash out fee 15 gcash").action)
    }

    @Test
    fun aDownPaymentOnACardIsSpendingNotPayingTheCard() {
        assertNotEquals(Action.PAID, read("down payment 5000 visa").action)
        assertNotEquals(Action.PAID, read("downpayment 5000 visa").action)
        assertEquals(Action.SPENT, read("paid down payment 5000 visa").action)
        assertEquals(Action.PAID, read("visa payment 5000").action)
    }
}
