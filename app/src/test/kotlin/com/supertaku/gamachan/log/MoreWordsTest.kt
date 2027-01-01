package com.supertaku.gamachan.log

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.entry.EntryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Money back, moving money, and suggesting the only account that fits. */
class MoreWordsTest {

    private fun card(line: String, accounts: List<AccountRow> = ACCOUNTS, past: List<Entry> = emptyList()) =
        readLog(line, accounts, past, TODAY).cards.single()

    private fun sides(line: String, accounts: List<AccountRow> = ACCOUNTS) =
        card(line, accounts).draft.let {
            assertEquals(line, EntryType.TRANSFER, it.type)
            it.accountId to it.toId
        }

    @Test
    fun pesoLettersAfterTheNumberAreTheAmount() {
        val draft = card("250php lunch").draft

        assertEquals("250", draft.amount)
        assertEquals("lunch", draft.note)
        assertEquals("1,250", card("1,250PHP rent").draft.amount)
    }

    @Test
    fun theOnlyAccountThatFitsIsSuggested() {
        val accounts = listOf(CASH, VISA, FOOD, SALARY)

        // Money in can only go to cash.
        val income = card("+ 15000 salary", accounts)
        assertEquals(CASH.id, income.draft.accountId)
        assertTrue(income.accountSuggested)

        val payment = card("transfer 500 visa", accounts)
        assertEquals(CASH.id, payment.draft.accountId)
        assertTrue(payment.accountSuggested)

        // Spending could be cash or the card.
        assertNull(card("coffee 80", accounts).draft.accountId)
    }

    @Test
    fun theOnlyPlaceForATransferIsSuggestedButNeverACard() {
        val two = listOf(CASH, BDO, FOOD)
        val transfer = card("transfer 500 bdo", two)
        assertEquals(CASH.id, transfer.draft.toId)
        assertTrue(transfer.toSuggested)

        // Turning it into a card payment would be one nobody typed.
        assertEquals(CASH.id to null, sides("transfer 500", listOf(CASH, VISA)))
    }

    @Test
    fun choosingWhereItComesFromCanLeaveOnePlaceToGo() {
        val accounts = listOf(CASH, BDO)
        val card = card("transfer 500", accounts)
        assertEquals(null to null, card.draft.accountId to card.draft.toId)

        val chosen = card.changed(card.draft.copy(accountId = BDO.id), accounts, emptyList())

        assertEquals(CASH.id, chosen.draft.toId)
        assertTrue(chosen.toSuggested)
    }

    @Test
    fun aRefundSuggestsTheAccountUsedForTheItem() {
        val past = listOf(
            Entry(
                Transaction(
                    1,
                    TODAY,
                    Event.Expense(Account(GCASH.id, GCASH.kind), Account(SHOPPING.id, SHOPPING.kind), 100_00),
                ),
                "shopee",
            ),
        )

        assertEquals(GCASH.id, card("+ 500 shopee refund", past = past).draft.accountId)
    }

    @Test
    fun refundIsARefund() {
        val draft = card("+ 500 shopee refund GCash").draft

        assertEquals(EntryType.REFUND, draft.type)
        assertEquals("shopee", draft.note)
        assertNull(draft.categoryId)
        assertEquals("500", draft.amount)
        assertEquals(GCASH.id, draft.accountId)
    }

    @Test
    fun takingOutCashPuttingItInAndPayingACardAreTransfers() {
        assertEquals(BDO.id to CASH.id, sides("Transfer 1000 BDO Cash"))
        assertEquals(CASH.id to GCASH.id, sides("Transfer 500 Cash GCash"))
        assertEquals(BDO.id to VISA.id, sides("Transfer 1000 BDO Visa"))
    }
}
