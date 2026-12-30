package com.supertaku.gamachan.receipt

import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.log.ACCOUNTS
import com.supertaku.gamachan.log.AmountChoice
import com.supertaku.gamachan.log.BDO
import com.supertaku.gamachan.log.CASH
import com.supertaku.gamachan.log.FOOD
import com.supertaku.gamachan.log.GCASH
import com.supertaku.gamachan.log.LogCard
import com.supertaku.gamachan.log.Missing
import com.supertaku.gamachan.log.TODAY
import com.supertaku.gamachan.log.VISA
import com.supertaku.gamachan.log.changed
import com.supertaku.gamachan.log.missing
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** From what a receipt says to the card the owner checks. */
class ReceiptCardTest {

    private fun card(receipt: Receipt): LogCard = receiptCard(receipt, ACCOUNTS, emptyList(), TODAY)

    private fun LogCard.choosing(accountId: Long? = draft.accountId, toId: Long? = draft.toId) =
        changed(draft.copy(accountId = accountId, toId = toId), ACCOUNTS, emptyList())

    private val march = LocalDate.of(2026, 3, 4)
    private val april = LocalDate.of(2026, 4, 3)

    @Test
    fun aPlainReceiptFillsTheCardAsTheLogBarWould() {
        val card = card(Receipt(listOf(125_00L), listOf(TODAY.minusDays(1)), "Acme Grocery"))

        assertEquals(EntryType.EXPENSE, card.draft.type)
        assertEquals("125.00", card.draft.amount)
        assertEquals("Acme Grocery", card.draft.note)
        assertEquals(TODAY.minusDays(1).toEpochDay(), card.draft.date)
        assertEquals(FOOD.id, card.draft.categoryId)
        assertTrue(card.categorySuggested)
        // With several accounts and nothing saved to go by, the account is asked for.
        assertNull(card.draft.accountId)
        assertEquals(listOf(Missing.ACCOUNT), card.missing(ACCOUNTS))
        assertEquals(PhotoRead(), card.photo)
    }

    @Test
    fun twoTotalsAreOfferedAndNeitherIsChosen() {
        val card = card(Receipt(listOf(100_00L, 112_00L), listOf(TODAY), "Acme Grocery"))

        assertEquals("", card.draft.amount)
        assertEquals(
            listOf(AmountChoice("100.00", "Acme Grocery"), AmountChoice("112.00", "Acme Grocery")),
            card.amounts,
        )
        assertTrue(Missing.AMOUNT in card.missing(ACCOUNTS))
    }

    @Test
    fun aDateThatCouldBeEitherOfTwoIsAsked() {
        val card = card(Receipt(listOf(125_00L), listOf(march, april), "Acme Grocery"))

        assertEquals(TODAY.toEpochDay(), card.draft.date)
        assertTrue(Missing.DATE in card.missing(ACCOUNTS))

        val picked = card.pickDate(april.toEpochDay())
        assertEquals(april.toEpochDay(), picked.draft.date)
        assertFalse(Missing.DATE in picked.missing(ACCOUNTS))

        // A date picked among the fields answers it too.
        val typed = card.changed(card.draft.copy(date = march.toEpochDay()), ACCOUNTS, emptyList())
        assertFalse(Missing.DATE in typed.missing(ACCOUNTS))
    }

    @Test
    fun noDateMeansTodayAndIsRemembered() {
        val card = card(Receipt(listOf(125_00L), store = "Acme Grocery"))

        assertEquals(TODAY.toEpochDay(), card.draft.date)
        assertTrue(card.photo?.noDate == true)
    }

    @Test
    fun aWalletsOwnScreenSuggestsThatWallet() {
        val card = card(Receipt(listOf(500_00L), listOf(TODAY), "Juan D.", wallet = "gcash"))

        assertEquals(GCASH.id, card.draft.accountId)
        assertTrue(card.accountSuggested)
    }

    @Test
    fun aFeeGetsItsOwnBoxForATransferAndGoesBackIntoTheAmount() {
        val card = card(Receipt(listOf(515_00L), listOf(TODAY), fee = 15_00L, wallet = "gcash"))
        assertEquals("515.00", card.draft.amount)

        val transfer = card
            .changed(card.draft.withType(EntryType.TRANSFER, ACCOUNTS), ACCOUNTS, emptyList())
            .choosing(accountId = GCASH.id)
            .choosing(toId = BDO.id)
        assertEquals("500.00", transfer.draft.amount)
        assertEquals("15.00", transfer.draft.fee)

        // A card payment has no fee box, so what left the account is one amount again.
        val payment = transfer.choosing(toId = VISA.id)
        assertEquals("515.00", payment.draft.amount)
        assertEquals("", payment.draft.fee)

        val cash = payment.choosing(toId = CASH.id)
        assertEquals("500.00", cash.draft.amount)
        assertEquals("15.00", cash.draft.fee)
    }
}
