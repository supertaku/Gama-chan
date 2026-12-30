package com.supertaku.gamachan.engine

import com.supertaku.gamachan.engine.Event.CardPayment
import com.supertaku.gamachan.engine.Event.CardPurchase
import com.supertaku.gamachan.engine.Event.InstallmentPurchase
import com.supertaku.gamachan.engine.Event.OpeningBalance
import com.supertaku.gamachan.engine.Event.RunningInstallment
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

/** Amounts are in centavos, so 500_00 is 500 pesos. */
class CardDueTest {

    private val bank = Account(1, AccountKind.BANK)
    private val card = Account(2, AccountKind.CREDIT_CARD)
    private val otherCard = Account(3, AccountKind.CREDIT_CARD)
    private val gadgets = Account(4, AccountKind.EXPENSE)

    private val ledger = Ledger()
    private val today = date(1, 7)

    private fun date(month: Int, day: Int, year: Int = 2027) = LocalDate.of(year, month, day)

    private fun record(event: Event, on: LocalDate = today) = ledger.add(on, event)

    private fun due(by: LocalDate, on: LocalDate = today, dueDay: Int? = 10, of: Account = card) =
        ledger.cardDue(of, dueDay, on, by)

    // 12,000 over 12 months, bought on 5 January.
    private fun buy(endedOn: LocalDate? = null) =
        record(InstallmentPurchase(card, gadgets, 12_000_00, months = 12, endedOn = endedOn), date(1, 5))

    @Test
    fun theNextDueDateIsTodayOrLater() {
        assertEquals(date(1, 7), nextDueDate(7, today))
        assertEquals(date(1, 10), nextDueDate(10, today))
        assertEquals(date(2, 5), nextDueDate(5, today))
        assertEquals(date(1, 5), nextDueDate(5, date(12, 20, year = 2026)))
    }

    @Test
    fun aShortMonthIsDueOnItsLastDay() {
        assertEquals(date(2, 28), nextDueDate(29, date(2, 1)))
        assertEquals(date(2, 28), nextDueDate(30, date(1, 31)))
        assertEquals(date(2, 28), nextDueDate(31, date(2, 1)))
        assertEquals(date(3, 31), nextDueDate(31, date(3, 1)))
        assertEquals(date(2, 29, year = 2028), nextDueDate(29, date(2, 1, year = 2028)))
    }

    @Test
    fun normalPurchasesAreDueInFullAndOnlyTheSharesDueByThen() {
        buy()
        record(CardPurchase(card, gadgets, 1_500_00))

        assertEquals(2_500_00L, due(by = date(1, 10)))
        assertEquals(3_500_00L, due(by = date(2, 10)))
        // A share due on the day itself counts.
        assertEquals(1_500_00L, due(by = date(1, 9)))
    }

    @Test
    fun paymentsComeOffAndItNeverGoesBelowZero() {
        buy()
        record(CardPurchase(card, gadgets, 1_500_00))
        record(CardPayment(bank, card, 2_000_00))
        assertEquals(500_00L, due(by = date(1, 10)))

        record(CardPayment(bank, card, 1_000_00))
        assertEquals(0L, due(by = date(1, 10)))
    }

    @Test
    fun aCardWithNothingDueOwesNothingNow() {
        assertEquals(0L, due(by = date(1, 10)))

        record(InstallmentPurchase(card, gadgets, 300_00, months = 3, firstMonth = YearMonth.of(2027, 3)))

        assertEquals(0L, due(by = date(1, 10)))
    }

    @Test
    fun oddCentavosAreInTheLastShare() {
        record(InstallmentPurchase(card, gadgets, 100_00, months = 3), date(1, 5))

        assertEquals(33_33L, due(by = date(1, 10)))
        assertEquals(66_66L, due(by = date(2, 10)))
        assertEquals(100_00L, due(by = date(3, 10)))
    }

    @Test
    fun aDueDayOf31CountsOnTheLastDayOfAShortMonth() {
        record(InstallmentPurchase(card, gadgets, 300_00, months = 3), date(1, 5))

        assertEquals(100_00L, due(by = date(2, 27), on = date(2, 1), dueDay = 31))
        assertEquals(200_00L, due(by = date(2, 28), on = date(2, 1), dueDay = 31))
    }

    @Test
    fun fromTheDayItEndedAllThatIsLeftIsDue() {
        buy(endedOn = date(1, 12))

        assertEquals(2_000_00L, due(by = date(2, 10), on = date(1, 11)))
        assertEquals(12_000_00L, due(by = date(2, 10), on = date(1, 12)))
    }

    @Test
    fun safeToSpendTakesOffExactlyWhatTheCardsHaveDue() {
        record(OpeningBalance(bank, 50_000_00), date(1, 1))
        buy()
        record(RunningInstallment(otherCard, gadgets, 900_00, 3, YearMonth.of(2027, 1)))
        record(CardPurchase(card, gadgets, 1_500_00))
        record(CardPurchase(otherCard, gadgets, 700_00))
        record(CardPayment(bank, card, 400_00))
        // The other card has no due day, and counts as due on the 1st.
        val budget = Budget(spendingAccounts = setOf(bank), cardDueDays = mapOf(card to 14))

        for (day in listOf(today, date(1, 16), date(1, 30), date(3, 2))) {
            val safe = ledger.safeToSpend(budget, day) as SafeToSpend.Enough
            val by = safe.payday.minusDays(1)
            val cards = due(by, day, dueDay = 14) + due(by, day, dueDay = null, of = otherCard)

            assertEquals("On $day", 50_000_00L - 400_00 - 500_00 - safe.amount, cards)
        }
        // Due the day before payday, so the card's next payment is the same figure.
        assertEquals(date(1, 14), nextDueDate(14, today))
    }

    private fun left(dueDay: Int?, on: LocalDate, transaction: Transaction) =
        (transaction.event as Event.Installment).sharesLeft(transaction.date, dueDay, on)

    @Test
    fun sharesLeftGoDownAsDueDatesPass() {
        val bought = buy()

        assertEquals(SharesLeft(12, 12_000_00), left(10, date(1, 7), bought))
        assertEquals(SharesLeft(12, 12_000_00), left(10, date(1, 10), bought))
        assertEquals(SharesLeft(11, 11_000_00), left(10, date(1, 11), bought))
        assertEquals(SharesLeft(0, 0), left(10, date(1, 1, year = 2028), bought))
    }

    @Test
    fun aRunningShareStillCountsAsLeftUntilADueDatePassesAfterItWasAdded() {
        val running = record(RunningInstallment(card, gadgets, 100_00, 3, YearMonth.of(2027, 1)), date(1, 12))

        assertEquals(SharesLeft(3, 100_00), left(10, date(1, 12), running))
        assertEquals(SharesLeft(3, 100_00), left(10, date(2, 10), running))
        assertEquals(SharesLeft(1, 33_34), left(10, date(2, 11), running))
    }

    @Test
    fun nothingIsLeftOfAnInstallmentThatEnded() {
        assertEquals(SharesLeft(0, 0), left(10, today, buy(endedOn = today)))
    }

    @Test
    fun theSharesAreEqualButForTheOddCentavosAtTheEnd() {
        assertEquals(Shares(33_33, 33_34), sharesOf(100_00, 3))
        assertEquals(Shares(100_00, 100_00), sharesOf(100_00, 1))
        assertEquals(Shares(0, 2), sharesOf(2, 3))
    }
}
