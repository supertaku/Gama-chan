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
        check("200 Jollibee Food", EntryType.EXPENSE, "Jollibee Food", category = FOOD)
    }

    @Test
    fun plusForSomethingBoughtIsMoneyThatCameBack() {
        check("+ 200 Jollibee Food", EntryType.REFUND, "Jollibee Food", category = FOOD)
        check("+ Jollibee 200 Food", EntryType.REFUND, "Jollibee Food", category = FOOD)
        check("+ 200 Jollibee Food Cash", EntryType.REFUND, "Jollibee Food", CASH, FOOD)
        check("+ 200 Jollibee Cash Food", EntryType.REFUND, "Jollibee Food", CASH, FOOD)
    }

    @Test
    fun minusIsSpending() {
        check("- 200 Jollibee Food", EntryType.EXPENSE, "Jollibee Food", category = FOOD)
        // The kind of spending is guessed, and "Expenses" is not in the note.
        check("- 200 Jollibee Expenses", EntryType.EXPENSE, "Jollibee", category = FOOD)
        check("- 200 Jollibee Cash", EntryType.EXPENSE, "Jollibee", CASH, FOOD)
        check("- 200 Jollibee Food Cash", EntryType.EXPENSE, "Jollibee Food", CASH, FOOD)
        check("\u2212 200 Jollibee GCash", EntryType.EXPENSE, "Jollibee", GCASH, FOOD)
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
        check("+ 200 Jollibee Visa", EntryType.REFUND, "Jollibee", VISA, FOOD)
        check("- 200 Jollibee Visa", EntryType.EXPENSE, "Jollibee", VISA, FOOD)
    }

    @Test
    fun theSignMayTouchTheNextWord() {
        check("+200 Jollibee Food", EntryType.REFUND, "Jollibee Food", category = FOOD)
        check("-Jollibee 200 Cash", EntryType.EXPENSE, "Jollibee", CASH, FOOD)
        check("Jollibee -200 Cash", EntryType.EXPENSE, "Jollibee", CASH, FOOD)
    }

    @Test
    fun aMinusNeedsNothingNamed() {
        check("- 200 Jollibee", EntryType.EXPENSE, "Jollibee", category = FOOD)
    }

    @Test
    fun wordsThatSayMoreAreKept() {
        check("- 500 withdraw BDO", EntryType.TRANSFER, "", BDO)
    }

    @Test
    fun aDashInsideALineIsNoSign() {
        check("7-eleven 85 Food", EntryType.EXPENSE, "7-eleven Food", category = FOOD)
        check("Jollibee - 200 Food", EntryType.EXPENSE, "Jollibee - Food", category = FOOD)
    }

    @Test
    fun theSignIsMarkedAndCanBeMadePlainText() {
        val sign = Span(0, 1)
        assertTrue(readLine("+ 500 Raffle GCash", ACCOUNTS, TODAY).marks.any { it.span == sign && it.meaning == Meaning.ACTION })
        assertNull(readLine("+ 500 Raffle GCash", ACCOUNTS, TODAY, listOf(sign)).action)
    }
}
