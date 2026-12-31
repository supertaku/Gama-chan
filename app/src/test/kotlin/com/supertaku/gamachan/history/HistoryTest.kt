package com.supertaku.gamachan.history

import android.content.Context
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.SystemAccounts
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.history.dayMoney
import com.supertaku.gamachan.history.signed
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HistoryTest {

    private val resources: Resources get() = ApplicationProvider.getApplicationContext<Context>().resources

    private val rows = listOf(
        AccountRow(1, AccountKind.CASH, "Cash"),
        AccountRow(2, AccountKind.BANK, "BDO"),
        AccountRow(3, AccountKind.CREDIT_CARD, "Visa"),
        AccountRow(4, AccountKind.OWES_ME, "Ana"),
        AccountRow(5, AccountKind.I_OWE, "Ben"),
        AccountRow(7, AccountKind.INCOME, "Salary"),
        AccountRow(8, AccountKind.EXPENSE, "Food"),
        AccountRow(9, AccountKind.EXPENSE, "Shopping"),
    )
    private val accounts = rows.map { Account(it.id, it.kind) }
    private val cash = accounts[0]
    private val bank = accounts[1]
    private val card = accounts[2]
    private val ana = accounts[3]
    private val ben = accounts[4]
    private val salary = accounts[5]
    private val food = accounts[6]
    private val shopping = accounts[7]

    private val today = LocalDate.of(2026, 12, 30)
    private val names get() = accountNames(resources, rows)

    private fun words(event: Event, note: String = "") =
        describe(resources, Entry(Transaction(1, today, event), note), names, today)

    private fun text(title: String, detail: String, amount: String, way: Way) =
        EntryText(title, detail, amount, way)

    @Test
    fun everyKindOfEventCanBeRead() {
        val january = YearMonth.of(2027, 1)
        val events = listOf(
            Event.Income(bank, salary, 10_000_00) to
                text("Salary", "BDO", "+₱10,000", Way.IN),
            Event.Expense(cash, food, 80_00) to
                text("Food", "Cash", "−₱80", Way.OUT),
            Event.Transfer(bank, cash, 1_000_00, fee = 15_00) to
                text("Transfer", "BDO → Cash, fee ₱15", "₱1,000", Way.NONE),
            Event.CardPurchase(card, food, 100_00) to
                text("Food", "Visa", "−₱100", Way.OUT),
            Event.CardPayment(bank, card, 100_00) to
                text("Card payment", "BDO → Visa", "₱100", Way.NONE),
            Event.CardCharge(card, SystemAccounts.FEES, 100_00) to
                text("Fees", "Card fee or interest, Visa", "−₱100", Way.OUT),
            Event.InstallmentPurchase(card, shopping, 3_000_00, 3) to
                text("Shopping", "Installment purchase, Visa, 3 months", "−₱3,000", Way.OUT),
            Event.RunningInstallment(card, shopping, 500_00, 1, january, endedOn = today) to
                text("Shopping", "Running installment, Visa, 1 month left, ended Today", "₱500", Way.NONE),
            Event.Refund(cash, food, 10_00) to
                text("Food", "Refund, Cash", "+₱10", Way.IN),
            Event.Borrow(cash, ben, 500_00) to
                text("Borrowed", "Ben → Cash", "+₱500", Way.IN),
            Event.Repay(cash, ben, principal = 100_00, interest = 5_00) to
                text("Repaid", "Cash → Ben, interest ₱5", "−₱105", Way.OUT),
            Event.Lend(cash, ana, 300_00) to
                text("Lent", "Cash → Ana", "−₱300", Way.OUT),
            Event.Collect(cash, ana, 100_00) to
                text("Collected", "Ana → Cash", "+₱100", Way.IN),
            Event.GiveUpLoan(ana, food, 50_00) to
                text("Food", "Loan given up, Ana", "−₱50", Way.OUT),
            Event.CardPurchaseForSomeone(card, ana, 40_00) to
                text("Card purchase for someone", "Visa → Ana", "₱40", Way.NONE),
            Event.BalanceCorrection(cash, -20_00) to
                text("Untracked spending", "Balance correction, Cash", "−₱20", Way.OUT),
            Event.BalanceCorrection(cash, 20_00) to
                text("Correction", "Balance correction, Cash", "+₱20", Way.IN),
            Event.OpeningBalance(bank, 5_000_00) to
                text("Opening balance", "BDO", "₱5,000", Way.NONE),
            Event.OpeningBalance(card, 100_00) to
                text("Opening balance", "Visa, owed", "₱100", Way.NONE),
            Event.OpeningBalance(ben, 100_00) to
                text("Opening balance", "Ben, owed", "₱100", Way.NONE),
        )
        val everyKind = Event::class.java.declaredClasses
            .filter { Event::class.java.isAssignableFrom(it) && !it.isInterface }
        assertEquals("A kind of event is not tried here", everyKind.toSet(), events.map { it.first.javaClass }.toSet())

        for ((event, expected) in events) assertEquals(event.toString(), expected, words(event))
    }

    @Test
    fun aNoteBecomesTheTitleAndTheRestMovesDown() {
        assertEquals(
            text("Coffee", "Food, Cash", "−₱80", Way.OUT),
            words(Event.Expense(cash, food, 80_00), "coffee"),
        )
        assertEquals(
            text("Rent share", "Transfer, BDO → Cash", "₱80", Way.NONE),
            words(Event.Transfer(bank, cash, 80_00), "rent share"),
        )
    }

    private fun entry(id: Long, date: LocalDate, event: Event, note: String = "") =
        Entry(Transaction(id, date, event), note)

    private val yesterday = today.minusDays(1)
    private val entries = listOf(
        entry(1, yesterday, Event.OpeningBalance(bank, 5_000_00)),
        entry(2, today, Event.Expense(cash, food, 80_00), "Coffee"),
        entry(3, today, Event.CardPurchase(card, shopping, 500_00), "shoes"),
        entry(4, yesterday, Event.Transfer(bank, cash, 100_00, fee = 15_00)),
        entry(5, yesterday, Event.CardPayment(bank, card, 500_00)),
        entry(6, today, Event.Refund(card, shopping, 100_00)),
        entry(7, today.minusDays(9), Event.Income(bank, salary, 10_000_00)),
    )

    private fun found(filter: HistoryFilter) = history(entries, filter, names).map { it.transaction.id }

    @Test
    fun listsTheNewestDayFirstAndTheNewestEntryFirstInIt() {
        assertEquals(listOf(6L, 3L, 2L, 5L, 4L, 1L, 7L), found(HistoryFilter()))
    }

    @Test
    fun searchLooksInNotesAndCategoryAndAccountNames() {
        fun search(query: String) = found(HistoryFilter(query = query))

        assertEquals(listOf(2L), search("coffee"))
        assertEquals(listOf(2L), search("  FOO "))
        assertEquals(listOf(6L, 3L), search("shopping"))
        assertEquals(listOf(6L, 3L, 5L), search("visa"))
        assertEquals(listOf(5L, 4L, 1L, 7L), search("bdo"))
        assertEquals(listOf(4L), search("fees"))
        assertEquals(listOf(1L), search("opening"))
        assertEquals(emptyList<Long>(), search("zzz"))
    }

    @Test
    fun filtersByAccountCategoryAndType() {
        // Both ends of a move count for an account.
        assertEquals(listOf(2L, 4L), found(HistoryFilter(accountId = cash.id)))
        assertEquals(listOf(6L, 3L, 5L), found(HistoryFilter(accountId = card.id)))
        assertEquals(listOf(6L, 3L), found(HistoryFilter(categoryId = shopping.id)))
        assertEquals(listOf(4L), found(HistoryFilter(categoryId = SystemAccounts.FEES.id)))
        // A card purchase is an expense, and a card payment is a transfer.
        assertEquals(listOf(3L, 2L), found(HistoryFilter(type = TypeGroup.EXPENSE)))
        assertEquals(listOf(5L, 4L), found(HistoryFilter(type = TypeGroup.TRANSFER)))
        assertEquals(listOf(6L), found(HistoryFilter(type = TypeGroup.REFUND)))
        assertEquals(listOf(7L), found(HistoryFilter(type = TypeGroup.INCOME)))
        assertEquals(listOf(1L), found(HistoryFilter(type = TypeGroup.ADJUSTMENT)))
    }

    @Test
    fun searchAndFiltersNarrowTogether() {
        assertEquals(listOf(3L), found(HistoryFilter(query = "shoes", accountId = card.id, type = TypeGroup.EXPENSE)))
        assertEquals(emptyList<Long>(), found(HistoryFilter(query = "shoes", accountId = cash.id)))
        assertTrue(HistoryFilter().isEmpty)
        assertFalse(HistoryFilter(query = "a").isEmpty)
    }

    private fun total(vararg events: Event) =
        dayMoney(events.mapIndexed { index, event -> entry(index + 1L, today, event) })?.signed()

    @Test
    fun aDaySaysWhatCameInAndWhatWasSpentApart() {
        assertEquals("−₱640", total(Event.Expense(cash, food, 140_00), Event.CardPurchase(card, food, 500_00)))
        // Pay does not hide the spending of its day, and a refund is less spent.
        assertEquals(
            "+₱10,000 · −₱70",
            total(
                Event.Income(bank, salary, 10_000_00),
                Event.Expense(cash, food, 80_00),
                Event.Refund(cash, food, 10_00),
            ),
        )
        assertEquals("+₱10", total(Event.Refund(cash, food, 10_00)))
        // Fees and interest are spending too.
        assertEquals("−₱15", total(Event.Transfer(bank, cash, 1_000_00, fee = 15_00)))
        assertEquals("−₱5", total(Event.Repay(cash, ben, principal = 100_00, interest = 5_00)))
        // A correction was neither spent nor earned that day.
        assertEquals(null, total(Event.BalanceCorrection(cash, -20_00), Event.BalanceCorrection(cash, 20_00)))
    }

    @Test
    fun moneyThatOnlyMovedHasNoTotal() {
        assertEquals(
            null,
            total(
                Event.OpeningBalance(bank, 5_000_00),
                Event.Transfer(bank, cash, 100_00),
                Event.CardPayment(bank, card, 100_00),
                Event.Lend(cash, ana, 300_00),
                Event.RunningInstallment(card, shopping, 500_00, 1, YearMonth.of(2027, 1)),
            ),
        )
        assertEquals(listOf("", "+₱1", "−₱1", "₱0"), listOf(null, 1_00L, -1_00L, 0L).map(::signedPesos))
    }

    @Test
    fun anInstallmentIsFoundByItsCategory() {
        // A running installment's category is in none of its postings.
        val running = entry(1, today, Event.RunningInstallment(card, shopping, 500_00, 2, YearMonth.of(2027, 1)))

        assertTrue(HistoryFilter(query = "shopping").matches(running, names))
        assertTrue(HistoryFilter(categoryId = shopping.id).matches(running, names))
    }
}
