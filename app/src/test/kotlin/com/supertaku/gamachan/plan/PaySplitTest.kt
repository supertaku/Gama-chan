package com.supertaku.gamachan.plan

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.changePayAccount
import com.supertaku.gamachan.data.closeAccount
import com.supertaku.gamachan.data.confirmPlanned
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.data.saveGoal
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.data.setAside
import com.supertaku.gamachan.data.setAsideForBill
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.keptUsed
import com.supertaku.gamachan.goals.SAVINGS
import com.supertaku.gamachan.goals.goalDues
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.goals.savingsGoal
import com.supertaku.gamachan.remind.Kept
import com.supertaku.gamachan.remind.reminding
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Pay split over the accounts: 18,000 into BDO, with bills in GCash and BDO, and an installment and goals in Maya. */
@RunWith(RobolectricTestRunner::class)
class PaySplitTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    /** A Friday. The next one is the 29th. */
    private val payday = LocalDate.of(2027, 1, 15)
    private val start = payday.minusDays(8)

    private lateinit var internet: BillDue
    private lateinit var rent: BillDue
    private lateinit var phone: BillDue
    private lateinit var loan: BillDue
    private var laptop = 0L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java).allowMainThreadQueries().build()
        store = Store(database)
        store.finishSetup(
            listOf(
                NewAccount("BDO", AccountKind.BANK, 800_00, forSpending = true, forPay = true),
                NewAccount("GCash", AccountKind.EWALLET, 0, forSpending = true),
                NewAccount("Maya", AccountKind.EWALLET, 0, forSpending = false),
            ),
            PaySchedule.DEFAULT,
            start,
            savings = SAVINGS,
            usualPay = 18_000_00,
        )
        internet = bill("Internet", 1_500_00, "GCash", 18)
        rent = bill("Rent", 5_000_00, "BDO", 20)
        phone = bill("Phone", 1_200_00, "Maya", 22)
        val lender = store.person(AccountKind.I_OWE, "Ana")
        store.add(start, Event.Borrow(account("BDO"), lender, 2_000_00), today = start)
        loan = due(
            store.savePlanned(
                PlannedRow(name = "Ana", amount = 800_00, firstDue = day(25), repeats = "monthly", accountId = id("BDO"), lenderId = lender.id),
            ),
            25,
        )
        laptop = store.saveGoal(
            GoalRow(name = "Laptop", target = 30_000_00, perPayday = 2_000_00, accountId = id("Maya")),
            start,
        )
        val savings = checkNotNull(store.snapshot().savingsGoal()).goal
        store.saveGoal(savings.copy(perPayday = 1_000_00), start)
    }

    @After
    fun close() = database.close()

    private fun day(day: Int) = LocalDate.of(2027, 1, day).toEpochDay()
    private fun due(id: Long, day: Int) = BillDue(id, day(day))
    private fun id(name: String) = store.accounts().first { it.name == name }.id
    private fun account(name: String) = store.accounts().first { it.name == name }.let { Account(it.id, it.kind) }
    private fun balance(name: String) = store.snapshot().run { balance(accounts.first { it.name == name }) }
    private fun savingsId() = checkNotNull(store.snapshot().savingsGoal()).goal.id

    private fun bill(name: String, amount: Long, from: String, day: Int) = due(
        store.savePlanned(
            PlannedRow(
                name = name,
                amount = amount,
                firstDue = day(day),
                repeats = "monthly",
                accountId = id(from),
                categoryId = id("Bills"),
            ),
        ),
        day,
    )

    private fun safe(on: LocalDate = payday) = store.snapshot().let { it.ledger.safeToSpend(it.budget(on), on) }
    private fun spendable() = (safe() as SafeToSpend.Enough).amount

    private fun form(pay: String = "18,000", unused: String = "", notYet: Set<Route> = emptySet()): Form.Sweldo {
        val book = store.snapshot()
        val shares = book.payShares(18_000_00, payday, payday)
        val draft = EntryDraft(date = payday.toEpochDay())
            .copy(type = EntryType.INCOME, amount = pay, accountId = id("BDO"), categoryId = id("Salary"))
        return Form.Sweldo(payday.toEpochDay(), draft, shares.goals, shares.bills, unused = unused, notYet = notYet)
    }

    private fun ready(bill: BillDue) = store.snapshot().setAsideFor(bill).sumOf { it.amount }

    private fun expected(form: Form.Sweldo) = store.snapshot().safeAfterPay(
        form.draft, payday, form.goals.centavos(), payday, form.move, form.bills.centavos(),
        com.supertaku.gamachan.setup.parseCentavos(form.unused) ?: 0L, form.notYet,
    )

    @Test
    fun aSetupKeepsSavingsWhereNothingIsSpentFrom() {
        assertEquals(id("Maya"), store.snapshot().savingsGoal()?.goal?.accountId)
    }

    @Test
    fun eachThingGetsItsMoneyInItsAccount() {
        // 800 and 2,000 borrowed were in BDO, less the cushion of 500.
        val form = form()
        val promised = expected(form)
        val saved = savePay(store, form, payday)

        assertEquals(1, saved.size)
        assertEquals(listOf(1_500_00L, 4_200_00L), listOf(balance("GCash"), balance("Maya")))
        assertEquals(2_800_00L + 18_000_00 - 1_500_00 - 4_200_00, balance("BDO"))
        assertEquals(listOf(1_500_00L, 5_000_00L, 1_200_00L, 800_00L), listOf(internet, rent, phone, loan).map(::ready))
        assertEquals(mapOf(id("Maya") to 2_000_00L), store.snapshot().goals().first { it.goal.id == laptop }.held)
        // 20,800 less 8,500 for payments, 3,000 for goals and the cushion.
        assertEquals(8_800_00L, spendable())
        assertEquals(promised, safe())
        val transfers = store.snapshot().entries.filter { it.transaction.event is Event.Transfer }
        assertEquals(setOf("For Internet", "For Phone, Savings and Laptop"), transfers.map { it.note }.toSet())
    }

    @Test
    fun undoAndDeletingThePayTakeAllOfItBack() {
        val before = store.snapshot()
        store.takeBack(savePay(store, form(), payday), payday)
        fun assertAsBefore() {
            val now = store.snapshot()
            assertEquals(before.entries, now.entries)
            assertEquals(before.plans.copy(paydays = emptyList()), now.plans.copy(paydays = emptyList()))
            assertEquals(emptyList<Any>(), now.plans.paydays.filter { it.transactionId != null })
        }
        assertAsBefore()

        val pay = savePay(store, form(), payday).single()
        val after = store.snapshot()
        val removal = store.delete(pay.id)
        assertEquals(before.entries, store.snapshot().entries)
        assertEquals(before.plans.goalMoves, store.snapshot().plans.goalMoves)
        assertEquals(before.plans.billMoney, store.snapshot().plans.billMoney)
        // Undo of that puts all of it back, and it still belongs together.
        store.takeBack(listOf(removal), payday)
        assertEquals(after.entries.toSet(), store.snapshot().entries.toSet())
        assertEquals(after.plans.billMoney.toSet(), store.snapshot().plans.billMoney.toSet())
        store.delete(pay.id)
        assertEquals(before.entries, store.snapshot().entries)
    }

    @Test
    fun aTransferNotMadeYetLeavesItsThingsWaiting() {
        val form = form(notYet = setOf(Route(id("BDO"), id("Maya"))))
        val promised = expected(form)
        savePay(store, form, payday)

        assertEquals(0L, balance("Maya"))
        assertEquals(listOf(1_500_00L, 0L), listOf(ready(internet), ready(phone)))
        val waiting = store.snapshot().goalDues(payday, payday).filter { it.ready }.map { it.goal.goal.name }
        assertEquals(setOf("Laptop", SAVINGS), waiting.toSet())
        // Either way it is not for spending.
        assertEquals(8_800_00L, spendable())
        assertEquals(promised, safe())
    }

    @Test
    fun oneTransferTakenBackIsNotReadyAgain() {
        savePay(store, form(), payday)
        val transfer = store.snapshot().entries.first { it.note == "For Internet" }
        store.delete(transfer.transaction.id)
        assertEquals(0L, ready(internet))
        assertEquals(5_000_00L, ready(rent))
        assertEquals(8_800_00L, spendable())
    }

    @Test
    fun aSmallerTransferHasLessForWhatComesLast() {
        savePay(store, form(), payday)
        val transfer = store.snapshot().entries.first { it.note == "For Phone, Savings and Laptop" }.transaction
        val event = transfer.event as Event.Transfer
        store.edit(transfer.id, payday, event.copy(amount = 3_500_00), "", payday)
        assertEquals(1_200_00L, ready(phone))
        val held = store.snapshot().goals().associate { it.goal.name to it.saved }
        assertEquals(mapOf(SAVINGS to 1_000_00L, "Laptop" to 1_300_00L), held)
        assertThrows(IllegalArgumentException::class.java) {
            store.edit(transfer.id, payday, Event.Expense(account("BDO"), account("Food"), 10_00), "", payday)
        }
    }

    @Test
    fun unusedMoneyGoesToTheAccountOfSavings() {
        assertEquals(2_300_00L, store.snapshot().unusedBefore(payday, payday))
        val form = form(unused = "700")
        val promised = expected(form)
        savePay(store, form, payday)
        assertEquals(4_900_00L, balance("Maya"))
        assertEquals(1_700_00L, store.snapshot().savingsGoal()?.saved)
        assertEquals(8_100_00L, spendable())
        assertEquals(promised, safe())
    }

    @Test
    fun unusedMoneyIsSavedEvenBeforeItsTransfer() {
        val form = form(unused = "700", notYet = setOf(Route(id("BDO"), id("Maya"))))
        val promised = expected(form)
        val saved = savePay(store, form, payday)
        assertEquals(mapOf(id("BDO") to 700_00L), store.snapshot().savingsGoal()?.held)
        assertEquals(8_100_00L, spendable())
        assertEquals(promised, safe())
        store.takeBack(saved, payday)
        assertEquals(0L, store.snapshot().savingsGoal()?.saved)
    }

    @Test
    fun aGoalStartsWithTheFirstPayThatIsStillToCome() {
        // Set up on a payday: its pay is in the balances already.
        val context = ApplicationProvider.getApplicationContext<Context>()
        val other = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java).allowMainThreadQueries().build()
        val fresh = Store(other)
        fresh.finishSetup(
            listOf(NewAccount("Cash", AccountKind.CASH, 5_000_00, forSpending = true)),
            PaySchedule.DEFAULT,
            payday,
            savings = SAVINGS,
        )
        val goal = fresh.snapshot().goals().single().goal
        fresh.saveGoal(goal.copy(perPayday = 1_000_00), payday)
        assertEquals(LocalDate.of(2027, 1, 29), fresh.snapshot().goalDues(payday, payday.plusDays(20)).first().date)
        other.close()
    }

    @Test
    fun twoPaymentsCannotBeReadyWithTheSameMoney() {
        store.add(start, Event.Transfer(account("BDO"), account("GCash"), 2_000_00), today = start)
        val water = bill("Water", 1_000_00, "GCash", 19)
        store.setAsideForBill(internet, id("GCash"), 1_500_00, today = start)
        val refused = assertThrows(IllegalArgumentException::class.java) {
            store.setAsideForBill(water, id("GCash"), 1_000_00, today = start)
        }
        assertEquals("₱1,500 in GCash is kept for Internet, so ₱500 is free. ₱500 more is needed.", refused.message)
        store.add(start, Event.Transfer(account("BDO"), account("GCash"), 500_00), today = start)
        store.setAsideForBill(water, id("GCash"), 1_000_00, today = start)
        assertEquals(1_000_00L, ready(water))
        // A goal cannot have it either.
        assertThrows(IllegalArgumentException::class.java) { store.setAside(laptop, id("GCash"), 1_00, start) }
    }

    @Test
    fun aLoanPaymentCanBeReadyAndIsTakenOffOnce() {
        savePay(store, form(), payday)
        val before = spendable()
        assertEquals(800_00L, ready(loan))
        val repay = Event.Repay(account("BDO"), account("Ana"), 800_00)
        store.confirmPlanned(loan.plannedId, LocalDate.of(2027, 1, 25), payday, repay, "", payday)
        assertEquals(before, spendable())
        assertEquals(emptyMap<Long, Long>(), store.snapshot().heldIn().filterKeys { it == id("BDO") }.filterValues { it != 5_000_00L })
    }

    @Test
    fun usingMoneyThatIsKeptIsToldBefore() {
        savePay(store, form(), payday)
        fun spend(amount: String, from: String) = EntryDraft(date = payday.toEpochDay())
            .copy(type = EntryType.EXPENSE, amount = amount, accountId = id(from), categoryId = id("Food"))
        val used = checkNotNull(store.snapshot().keptUsed(listOf(spend("300", "GCash"))))
        assertEquals(Triple("GCash", 300_00L, "Internet"), Triple(used.account.name, used.amount, used.names))
        // The bill itself may use it, and so may anything out of what is free.
        assertNull(store.snapshot().keptUsed(listOf(spend("1,500", "GCash")), setOf(internet)))
        assertNull(store.snapshot().keptUsed(listOf(spend("9,000", "BDO"))))

        store.add(payday, Event.Expense(account("GCash"), account("Food"), 300_00), today = payday)
        assertTrue(store.snapshot().lacksKept(id("GCash")))
        val reminded = store.snapshot().reminding(payday).first { it.name == "Internet" }
        assertEquals(Kept.SHORT to "GCash", reminded.kept to reminded.places)
    }

    @Test
    fun aClosedAccountHandsOnWhatIsKeptInIt() {
        savePay(store, form(), payday)
        store.closeAccount(id("Maya"), id("GCash"), payday)
        assertEquals(emptyList<Unconnected>(), store.snapshot().unconnected(payday))
        assertEquals(setOf(id("GCash")), store.snapshot().goals().map { it.goal.accountId }.toSet())
        assertEquals(id("GCash"), store.plans().planned.first { it.name == "Phone" }.accountId)
    }

    @Test
    fun theSalaryHasItsAccount() {
        assertEquals(id("BDO"), store.snapshot().payDraft(payday).accountId)
        store.changePayAccount(id("GCash"))
        assertEquals(id("GCash"), store.snapshot().payDraft(payday).accountId)
        // Closed, the pay goes to where the rest went.
        store.closeAccount(id("GCash"), id("Maya"), payday)
        assertEquals(id("Maya"), store.snapshot().payAccount())
        assertThrows(IllegalArgumentException::class.java) { store.changePayAccount(id("GCash")) }
        assertThrows(IllegalArgumentException::class.java) { store.changePayAccount(id("Food")) }
    }

    @Test
    fun aSalaryWithoutAnAccountIsAskedForItOnce() {
        // As for someone from before it was asked in the setup.
        store.dao.save(store.row().copy(payAccountId = null))
        assertNull(store.snapshot().payAccount())
        savePay(store, form(), payday)
        assertEquals(id("BDO"), store.snapshot().payAccount())
    }

    @Test
    fun aGoalWithoutAnAccountIsNamed() {
        store.saveGoal(GoalRow(name = "Trip", target = 0, perPayday = 100_00), start)
        assertEquals(listOf("Trip"), store.snapshot().unconnected(start).map { it.name })
        // Its share stays with the pay until one is picked.
        savePay(store, form(), payday)
        assertEquals(setOf(id("BDO")), store.snapshot().goals().first { it.goal.name == "Trip" }.held.keys)
        assertEquals(savingsId(), store.snapshot().savingsGoal()?.goal?.id)
    }
}
