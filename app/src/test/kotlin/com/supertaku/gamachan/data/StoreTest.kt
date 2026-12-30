package com.supertaku.gamachan.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SystemAccounts
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StoreTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store
    private val today = LocalDate.of(2026, 12, 30)

    // A real file, so closing and opening it again is what a restart of the app does.
    private fun open() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.databaseBuilder(context, GamachanDatabase::class.java, GamachanDatabase.FILE)
            .allowMainThreadQueries()
            .build()
        store = Store(database)
    }

    private fun reopen() {
        database.close()
        open()
    }

    @Before
    fun setUp() = open()

    @After
    fun tearDown() = database.close()

    @Test
    fun everyKindOfEventSurvivesSavingAndLoading() {
        val cash = store.addAccount(AccountKind.CASH, "Cash", forSpending = true)
        val bank = store.addAccount(AccountKind.BANK, "Bank")
        val card = store.addAccount(AccountKind.CREDIT_CARD, "Card", dueDay = 5)
        val ana = store.addAccount(AccountKind.OWES_ME, "Ana")
        val ben = store.addAccount(AccountKind.I_OWE, "Ben")
        val pool = store.addAccount(AccountKind.PALUWAGAN, "Office")
        val salary = store.addAccount(AccountKind.INCOME, "Salary")
        val food = store.addAccount(AccountKind.EXPENSE, "Food")
        val january = YearMonth.of(2027, 1)

        val events = listOf(
            Event.Income(bank, salary, 10_000_00),
            Event.Expense(cash, food, 1),
            Event.Transfer(bank, cash, 100_00),
            Event.Transfer(bank, cash, 100_00, fee = 15_00),
            // No fee, but not the usual fee category. It is in no posting, so it is easy to lose.
            Event.Transfer(bank, cash, 100_00, fee = 0, feeCategory = food),
            Event.CardPurchase(card, food, 100_00),
            Event.CardPayment(bank, card, 100_00),
            Event.CardCharge(card, SystemAccounts.FEES, 100_00),
            Event.InstallmentPurchase(card, food, 1_000_01, 3),
            Event.InstallmentPurchase(card, food, 1_000_00, 3, january, endedOn = today.plusDays(10)),
            Event.RunningInstallment(card, food, 500_00, 2, january),
            Event.RunningInstallment(card, food, 500_00, 2, january, endedOn = today),
            Event.Refund(cash, food, 10_00),
            Event.Refund(card, food, 10_00),
            Event.Borrow(cash, ben, 500_00),
            Event.Repay(cash, ben, principal = 200_00),
            Event.Repay(cash, ben, principal = 100_00, interest = 5_00, interestCategory = food),
            Event.Repay(cash, ben, principal = 0, interest = 5_00),
            Event.Lend(cash, ana, 300_00),
            Event.Collect(cash, ana, 100_00),
            Event.GiveUpLoan(ana, food, 50_00),
            Event.CardPurchaseForSomeone(card, ana, 40_00),
            Event.PaluwaganContribution(cash, pool, 100_00),
            Event.PaluwaganPayout(cash, pool, 300_00),
            Event.BalanceCorrection(cash, -20_00),
            Event.BalanceCorrection(cash, 20_00),
            Event.OpeningBalance(bank, 5_000_00),
            Event.OpeningBalance(pool, -100_00),
            Event.OpeningBalance(card, 100_00),
        )
        val everyKind = Event::class.java.declaredClasses
            .filter { Event::class.java.isAssignableFrom(it) && !it.isInterface }
        assertEquals("A kind of event is not tried here", everyKind.toSet(), events.map { it.javaClass }.toSet())

        val saved = events.map { store.add(today, it) }
        reopen()

        assertEquals(saved, store.ledger().transactions)
    }

    @Test
    fun accountsKeepEverythingAboutThem() {
        val cash = store.addAccount(AccountKind.CASH, "Cash", forSpending = true)
        val card = store.addAccount(AccountKind.CREDIT_CARD, "Card", dueDay = 25)
        val bills = store.addAccount(AccountKind.EXPENSE, "Bills", neverFlexible = true)
        reopen()

        assertEquals(
            listOf(
                AccountRow(cash.id, AccountKind.CASH, "Cash", forSpending = true),
                AccountRow(card.id, AccountKind.CREDIT_CARD, "Card", dueDay = 25),
                AccountRow(bills.id, AccountKind.EXPENSE, "Bills", neverFlexible = true),
            ),
            store.accounts(),
        )
        assertEquals(listOf(1L, 2L, 3L), store.accounts().map { it.id })
    }

    @Test
    fun aDeletedIdIsNotUsedAgainAfterARestart() {
        val (cash, food) = cashAndFood()
        store.add(today, Event.Expense(cash, food, 1_00))
        val newest = store.add(today, Event.Expense(cash, food, 2_00))
        store.delete(newest.id)
        reopen()

        assertEquals(newest.id + 1, store.add(today, Event.Expense(cash, food, 3_00)).id)
    }

    @Test
    fun anEditAndADeleteAreSaved() {
        val (cash, food) = cashAndFood()
        val first = store.add(today, Event.Expense(cash, food, 1_00))
        val second = store.add(today, Event.Expense(cash, food, 2_00))

        val edited = store.edit(first.id, today.minusDays(1), Event.Expense(cash, food, 5_00))
        store.delete(second.id)
        reopen()

        assertEquals(listOf(edited), store.ledger().transactions)
    }

    @Test
    fun aRefusedChangeIsNotWritten() {
        val cash = store.addAccount(AccountKind.CASH, "Cash")
        val ben = store.addAccount(AccountKind.I_OWE, "Ben")
        val borrow = store.add(today, Event.Borrow(cash, ben, 100_00))
        val repay = store.add(today, Event.Repay(cash, ben, 60_00))
        val before = store.ledger().transactions

        val tooMuch = assertThrows(IllegalArgumentException::class.java) {
            store.add(today, Event.Repay(cash, ben, 50_00))
        }
        assertEquals("That is more than is left on this loan", tooMuch.message)
        assertThrows(IllegalArgumentException::class.java) {
            store.edit(repay.id, today, Event.Repay(cash, ben, 200_00))
        }
        val broken = assertThrows(IllegalArgumentException::class.java) { store.delete(borrow.id) }
        assertEquals("That would take a loan below zero. Fix the later payment first.", broken.message)

        reopen()
        assertEquals(before, store.ledger().transactions)
        // The refused add did not use up an id either.
        assertEquals(repay.id + 1, store.add(today, Event.Repay(cash, ben, 40_00)).id)
    }

    @Test
    fun anAccountThatIsNotSavedIsRefused() {
        val (cash, food) = cashAndFood()

        assertThrows(IllegalArgumentException::class.java) {
            store.add(today, Event.Expense(Account(99, AccountKind.CASH), food, 1_00))
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.add(today, Event.Expense(Account(cash.id, AccountKind.BANK), food, 1_00))
        }
        assertEquals(emptyList<Any>(), store.ledger().transactions)
    }

    @Test
    fun loadsAHistoryThatWouldFailOneEntryAtATime() {
        val cash = store.addAccount(AccountKind.CASH, "Cash")
        val ben = store.addAccount(AccountKind.I_OWE, "Ben")
        val first = store.add(today, Event.Borrow(cash, ben, 100_00))
        val repay = store.add(today, Event.Repay(cash, ben, 100_00))
        val second = store.add(today, Event.Borrow(cash, ben, 100_00))
        // Now the only repayment has a lower id than the only loan.
        store.delete(first.id)
        reopen()

        assertEquals(listOf(repay, second), store.ledger().transactions)
        assertEquals(second.id + 1, store.add(today, Event.Borrow(cash, ben, 1_00)).id)
    }

    @Test
    fun setupSavesAccountsCategoriesBalancesAndSettings() {
        val schedule = PaySchedule.Weekly(DayOfWeek.SATURDAY)

        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, 1_500_50, forSpending = true),
                NewAccount("Savings", AccountKind.BANK, 0, forSpending = false),
                NewAccount("Card", AccountKind.CREDIT_CARD, 2_000_00, forSpending = false),
            ),
            schedule,
            today,
        )
        reopen()

        val accounts = store.accounts()
        assertEquals(
            listOf("Food", "Transport", "Bills", "Home", "Family", "Health", "Shopping", "Fun"),
            accounts.filter { it.kind == AccountKind.EXPENSE }.map { it.name },
        )
        assertEquals(listOf("Bills", "Family"), accounts.filter { it.neverFlexible }.map { it.name })
        assertEquals(listOf("Salary"), accounts.filter { it.kind == AccountKind.INCOME }.map { it.name })
        assertEquals(listOf("Cash"), accounts.filter { it.forSpending }.map { it.name })

        val ledger = store.ledger()
        // The zero balance made no entry.
        assertEquals(2, ledger.transactions.size)
        assertEquals(List(2) { today }, ledger.transactions.map { it.date })
        assertEquals(1_500_50L - 2_000_00, ledger.netWorth())
        assertEquals(2_000_00L, ledger.owed())

        assertEquals(Settings(schedule, 500_00, recordsSince = today, setupFinished = true), store.settings())
    }

    @Test
    fun setupCannotBeSavedTwice() {
        val accounts = listOf(NewAccount("Cash", AccountKind.CASH, 100_00, forSpending = true))
        store.finishSetup(accounts, PaySchedule.DEFAULT, today)
        val saved = store.accounts()

        store.finishSetup(accounts, PaySchedule.DEFAULT, today.plusDays(1))

        assertEquals(saved, store.accounts())
        assertEquals(1, store.ledger().transactions.size)
        assertEquals(today, store.settings().recordsSince)
    }

    @Test
    fun beforeSetupTheSettingsAreTheDefaults() {
        assertEquals(Settings(PaySchedule.DEFAULT, 500_00, recordsSince = null, setupFinished = false), store.settings())
    }

    @Test
    fun everyPayScheduleSurvivesAsText() {
        val schedules = listOf(
            PaySchedule.DEFAULT,
            PaySchedule.Monthly(setOf(1)),
            PaySchedule.Weekly(DayOfWeek.MONDAY),
            PaySchedule.Irregular(emptySet()),
            PaySchedule.Irregular(setOf(today, today.plusDays(9))),
        )

        assertEquals(schedules, schedules.map { PayScheduleText.read(PayScheduleText.write(it)) })
        assertEquals(PaySchedule.DEFAULT, PayScheduleText.read(PayScheduleText.DEFAULT))
    }

    private fun cashAndFood() =
        store.addAccount(AccountKind.CASH, "Cash") to store.addAccount(AccountKind.EXPENSE, "Food")
}
