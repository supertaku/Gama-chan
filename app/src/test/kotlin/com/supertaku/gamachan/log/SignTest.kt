package com.supertaku.gamachan.log

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.entry.EntryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A + is money in and a - is money out, whatever the order of the words. */
class SignTest {

    private fun check(line: String, type: EntryType, note: String, account: AccountRow? = null, category: AccountRow? = null) {
        val draft = readLog(line, ACCOUNTS, emptyList(), TODAY).cards.single().draft
        assertEquals(line, type, draft.type)
        assertEquals(line, note, draft.note)
        assertEquals(line, account?.id, draft.accountId)
        assertEquals(line, category?.id, draft.categoryId)
    }

    @Test
    fun noSignIsSpending() {
        check("200 Jollibee Food", EntryType.EXPENSE, "Jollibee", category = FOOD)
    }

    @Test
    fun plusIsMoneyReceivedWhateverIsNamed() {
        // A budget is only spent from, so Food is only a word.
        check("+ 200 Jollibee Food", EntryType.INCOME, "Jollibee Food")
        check("+ 200 Jollibee Food Cash", EntryType.INCOME, "Jollibee Food", CASH)
        check("refund 200 Jollibee Food Cash", EntryType.REFUND, "Jollibee", CASH, FOOD)
    }

    @Test
    fun theSignWinsOverTheWords() {
        fun type(line: String) = readLog(line, ACCOUNTS, emptyList(), TODAY).cards.single().draft.type
        assertEquals(EntryType.EXPENSE, type("- 5000 salary Yaya Cash"))
        assertEquals(EntryType.EXPENSE, type("- 200 received Cash"))
        assertEquals(EntryType.INCOME, type("+ 500 paid Cash"))
        assertEquals(EntryType.INCOME, type("+ 500 bought Cash"))
        assertEquals(EntryType.BORROW, type("+ 500 lent Ben Cash"))
        assertEquals(EntryType.LEND, type("- 500 borrowed Ben Cash"))
    }

    @Test
    fun minusIsSpending() {
        check("- 200 Jollibee Food", EntryType.EXPENSE, "Jollibee", category = FOOD)
        // "Expenses" is not in the note, and no category is guessed.
        check("- 200 Jollibee Expenses", EntryType.EXPENSE, "Jollibee")
        check("- 200 Jollibee Cash", EntryType.EXPENSE, "Jollibee", CASH)
        check("- 200 Jollibee Food Cash", EntryType.EXPENSE, "Jollibee", CASH, FOOD)
        check("\u2212 200 Jollibee GCash", EntryType.EXPENSE, "Jollibee", GCASH)
    }

    @Test
    fun plusIsMoneyReceived() {
        check("+ 500 GCash", EntryType.INCOME, "", GCASH)
        check("+ 18000 Salary BDO", EntryType.INCOME, "", BDO, SALARY)
        check("+ 500 Raffle GCash", EntryType.INCOME, "Raffle", GCASH)
        check("+ 5000 Income", EntryType.INCOME, "")
        check("+ 200 Jollibee", EntryType.INCOME, "Jollibee")
    }

    @Test
    fun moneyBackOnACardIsNoIncome() {
        check("+ 200 Jollibee Visa", EntryType.REFUND, "Jollibee", VISA)
        check("- 200 Jollibee Visa", EntryType.EXPENSE, "Jollibee", VISA)
    }

    @Test
    fun theSignMayTouchTheNextWord() {
        check("+200 Jollibee Cash", EntryType.INCOME, "Jollibee", CASH)
        check("-Jollibee 200 Cash", EntryType.EXPENSE, "Jollibee", CASH)
        check("Jollibee -200 Cash", EntryType.EXPENSE, "Jollibee", CASH)
    }

    @Test
    fun aMinusNeedsNothingNamed() {
        check("- 200 Jollibee", EntryType.EXPENSE, "Jollibee")
    }

    @Test
    fun wordsThatSayMoreAreKept() {
        check("- 500 withdraw BDO", EntryType.TRANSFER, "", BDO)
    }

    @Test
    fun aDashInsideALineIsNoSign() {
        check("7-eleven 85 Food", EntryType.EXPENSE, "7-eleven", category = FOOD)
        check("Jollibee - 200 Food", EntryType.EXPENSE, "Jollibee -", category = FOOD)
    }

    @Test
    fun theSignIsMarkedAndCanBeMadePlainText() {
        val sign = Span(0, 1)
        assertTrue(readLine("+ 500 Raffle GCash", ACCOUNTS, TODAY).marks.any { it.span == sign && it.meaning == Meaning.ACTION })
        assertNull(readLine("+ 500 Raffle GCash", ACCOUNTS, TODAY, listOf(sign)).action)
    }
}
