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

/** The words added after the task 7 review, and suggesting the only account that fits. */
class MoreWordsTest {

    private fun card(line: String, accounts: List<AccountRow> = ACCOUNTS, past: List<Entry> = emptyList()) =
        readLog(line, accounts, past, TODAY).cards.single()

    private fun sides(line: String, accounts: List<AccountRow> = ACCOUNTS) =
        card(line, accounts).draft.let {
            assertEquals(line, EntryType.TRANSFER, it.type)
            it.accountId to it.toId
        }

    @Test
    fun refundIsARefund() {
        val draft = card("refund shopee 500").draft

        assertEquals(EntryType.REFUND, draft.type)
        assertEquals("shopee", draft.note)
        assertEquals(SHOPPING.id, draft.categoryId)
        assertEquals("500.00", draft.amount)

        assertEquals(EntryType.REFUND, card("received refund 500 to GCash").draft.type)
        assertEquals(GCASH.id, card("received refund 500 to GCash").draft.accountId)
    }

    @Test
    fun payAndPaymentWithACardNameAreACardPayment() {
        for (line in listOf("pay visa 500", "payment visa 500", "pay utang visa 500")) {
            val draft = card(line).draft
            assertEquals(line, EntryType.TRANSFER, draft.type)
            assertEquals(line, VISA.id, draft.toId)
            assertEquals(line, "", draft.note)
        }
    }

    @Test
    fun payWithoutACardIsOnlyAWord() {
        assertEquals("down payment motor", card("down payment 500 motor").draft.note)
        assertEquals(EntryType.EXPENSE, card("overtime pay 500").draft.type)
    }

    @Test
    fun bayadWithACardNameStaysACardPayment() {
        val draft = card("bayad lunch 150 visa").draft

        assertEquals(EntryType.TRANSFER, draft.type)
        assertEquals(VISA.id, draft.toId)
    }

    @Test
    fun withdrawMovesMoneyFromTheBankToTheOnlyCash() {
        for (line in listOf("withdraw 2000 bdo", "withdraw 2000 from bdo", "withdraw 2000 sa bdo", "nag-withdraw 2k BDO")) {
            assertEquals(line, BDO.id to CASH.id, sides(line))
        }
        // The cash was not typed, so it says it is a guess.
        assertTrue(card("withdraw 2000 bdo").toSuggested)
        assertFalse(card("withdraw 2000 bdo").accountSuggested)
    }

    @Test
    fun cashNamedInAWithdrawalIsWhereItGoes() {
        for (line in listOf("withdraw 500 cash from bdo", "withdraw 500 cash bdo", "withdraw 500 bdo cash")) {
            assertEquals(line, BDO.id to CASH.id, sides(line))
            assertFalse(line, card(line).toSuggested)
        }
        assertEquals(BDO.id to GCASH.id, sides("withdraw 500 bdo to gcash"))
    }

    @Test
    fun cashInABankBesideWithdrawIsStillMoneyTakenOut() {
        for (line in listOf("withdraw cash in bdo 500", "withdraw 500 cash in bdo")) {
            assertEquals(line, BDO.id to CASH.id, sides(line))
        }
    }

    @Test
    fun aWithdrawalFeeIsSpending() {
        for (line in listOf("withdrawal fee 18 bdo", "paid withdrawal fee 18 bdo")) {
            assertEquals(line, EntryType.EXPENSE, card(line).draft.type)
        }
    }

    @Test
    fun withTwoCashAccountsAWithdrawalAsksWhereItGoes() {
        val accounts = ACCOUNTS + AccountRow(30, com.supertaku.gamachan.engine.AccountKind.CASH, "Coin jar")

        assertEquals(BDO.id to null, sides("withdraw 2000 bdo", accounts))
        assertEquals(listOf(Missing.DESTINATION), card("withdraw 2000 bdo", accounts).missing(accounts))
    }

    @Test
    fun aCardCannotBeWithdrawnFrom() {
        val card = card("withdraw 2000 visa")

        assertNull(card.draft.accountId)
        assertEquals(CASH.id, card.draft.toId)
        assertEquals(listOf(Missing.ACCOUNT), card.missing(ACCOUNTS))
    }

    @Test
    fun cashInGoesIntoTheEwallet() {
        for (line in listOf(
            "cash in 500 gcash from bdo",
            "cash-in 500 bdo gcash",
            "cashin 500 sa gcash galing bdo",
            "500 cash in gcash from bdo",
        )) {
            assertEquals(line, BDO.id to GCASH.id, sides(line))
            assertEquals(line, "", card(line).draft.note)
        }
        assertEquals(null to GCASH.id, sides("cash-in gcash 500"))
        // "Cash" after "from" is the cash account.
        assertEquals(CASH.id to GCASH.id, sides("cash in gcash 500 from cash"))
    }

    @Test
    fun cashInWithNothingNamedAsksBoth() {
        assertEquals(null to null, sides("cash in 500"))
        assertEquals(BDO.id to null, sides("cash in 500 from bdo"))
    }

    @Test
    fun cashInNeverComesOutOfACard() {
        assertEquals(null to GCASH.id, sides("cash in 500 gcash from visa"))
    }

    @Test
    fun cashInTheMiddleOfAnOrdinaryLineIsNotACashIn() {
        for (line in listOf("paid cash in jollibee 150", "jollibee 150 cash in full", "spent 500 cash in gcash")) {
            assertEquals(line, EntryType.EXPENSE, card(line).draft.type)
        }
        assertEquals(CASH.id, card("paid cash in jollibee 150").draft.accountId)
    }

    @Test
    fun gastosIsSpending() {
        val draft = card("gastos 90 merienda").draft

        assertEquals(EntryType.EXPENSE, draft.type)
        assertEquals("merienda", draft.note)
        assertEquals(FOOD.id, draft.categoryId)
    }

    @Test
    fun pesoLettersAfterTheNumberAreTheAmount() {
        val draft = card("250php lunch").draft

        assertEquals("250.00", draft.amount)
        assertEquals("lunch", draft.note)
        assertEquals("1,250.00", card("1,250PHP rent").draft.amount)
    }

    @Test
    fun milkTeaIsFood() {
        val card = card("milk tea 120")

        assertEquals(FOOD.id, card.draft.categoryId)
        assertTrue(card.categorySuggested)
    }

    @Test
    fun theOnlyAccountThatFitsIsSuggested() {
        val accounts = listOf(CASH, VISA, FOOD, SALARY)

        // Money in can only go to cash.
        val income = card("sweldo 15000", accounts)
        assertEquals(CASH.id, income.draft.accountId)
        assertTrue(income.accountSuggested)

        val payment = card("pay visa 500", accounts)
        assertEquals(CASH.id, payment.draft.accountId)
        assertTrue(payment.accountSuggested)

        // Spending could be cash or the card.
        assertNull(card("coffee 80", accounts).draft.accountId)
    }

    @Test
    fun anAccountTypedThatCannotBeUsedIsStillAsked() {
        assertNull(card("received 500 Visa", listOf(CASH, VISA, SALARY)).draft.accountId)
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
    fun changingWhereAWithdrawalComesFromKeepsWhereItGoes() {
        val card = card("withdraw 2000 bdo")

        val chosen = card.changed(card.draft.copy(accountId = MARIBANK.id), ACCOUNTS, emptyList())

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

        assertEquals(GCASH.id, card("refund shopee 500", past = past).draft.accountId)
    }
}
