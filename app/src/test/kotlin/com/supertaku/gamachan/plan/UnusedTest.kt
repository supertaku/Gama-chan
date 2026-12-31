package com.supertaku.gamachan.plan

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.changeCushion
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.goals.SAVINGS
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.goals.savingsGoal
import com.supertaku.gamachan.settings.savePayday
import com.supertaku.gamachan.settings.toSetupPay
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What is left of the last pay goes to Savings when the next one arrives. */
@RunWith(RobolectricTestRunner::class)
class UnusedTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    /** The paydays are Friday the 15th and Friday the 29th. */
    private val payday = LocalDate.of(2027, 1, 15)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java).allowMainThreadQueries().build()
        store = Store(database)
        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, 1_000_00, forSpending = true),
                NewAccount("GCash", AccountKind.EWALLET, 3_000_00, forSpending = true),
                NewAccount("BDO", AccountKind.BANK, 0, forSpending = true),
            ),
            PaySchedule.DEFAULT,
            payday.minusDays(8),
            savings = SAVINGS,
        )
        store.changeCushion(0)
    }

    @After
    fun close() = database.close()

    private fun id(name: String) = store.accounts().first { it.name == name }.id

    private fun account(name: String) = store.accounts().first { it.name == name }.let { Account(it.id, it.kind) }

    private fun bill(due: LocalDate, amount: Long) = store.savePlanned(
        PlannedRow(
            name = "Rent",
            amount = amount,
            firstDue = due.toEpochDay(),
            repeats = "monthly",
            accountId = id("Cash"),
            categoryId = id("Bills"),
        ),
    )

    private fun form(pay: String, unused: String) = Form.Sweldo(
        payday.toEpochDay(),
        EntryDraft(date = payday.toEpochDay()).copy(
            type = EntryType.INCOME,
            amount = pay,
            accountId = id("BDO"),
            categoryId = id("Salary"),
        ),
        unused = unused,
    )

    private fun safe() = (store.snapshot().let { it.ledger.safeToSpend(it.budget(payday), payday) } as SafeToSpend.Enough).amount

    @Test
    fun aNewOwnerStartsWithSavingsWithoutAnEnd() {
        val goal = store.snapshot().goals().single().goal
        assertEquals(listOf(SAVINGS, 0L, null, null), listOf(goal.name, goal.target, goal.perPayday, goal.wantedBy))
    }

    @Test
    fun whatIsDueAfterThePaydayIsForTheNewPay() {
        assertEquals(4_000_00L, store.snapshot().unusedBefore(payday, payday))
        bill(payday.plusDays(3), 2_500_00)
        assertEquals(4_000_00L, store.snapshot().unusedBefore(payday, payday))
        // One that should have been paid already is still taken off.
        bill(payday.minusDays(2), 700_00)
        assertEquals(3_300_00L, store.snapshot().unusedBefore(payday, payday))
    }

    @Test
    fun itIsSetAsideWhereItIsAndUndoneWithThePay() {
        val before = store.snapshot()
        val made = savePay(store, form("20,000", "3,500"), payday)

        assertEquals(mapOf(id("GCash") to 3_000_00L, id("Cash") to 500_00L), store.snapshot().savingsGoal()?.held)
        assertEquals(20_500_00L, safe())
        // No account has other money than before.
        assertEquals(3_000_00L, store.snapshot().run { balance(accounts.first { it.name == "GCash" }) })

        store.takeBack(made, payday)
        assertEquals(before.plans.goalMoves, store.snapshot().plans.goalMoves)
    }

    @Test
    fun changingWhereThePayWentLeavesItWhereItIs() {
        val pay = savePay(store, form("20,000", "3,000"), payday).single()
        store.edit(pay.id, payday, Event.Income(account("Cash"), account("Salary"), 20_000_00), "", payday)
        assertEquals(mapOf(id("GCash") to 3_000_00L), store.snapshot().savingsGoal()?.held)
    }

    @Test
    fun moreThanThereIsIsRefused() {
        assertThrows(IllegalArgumentException::class.java) { savePay(store, form("20,000", "4,000.01"), payday) }
        assertEquals(2, store.snapshot().entries.size)
    }

    @Test
    fun itNeverLeavesTheNewPayShort() {
        fun filled(pay: String) = store.snapshot().unusedFor(form(pay, "").draft, payday, emptyMap(), payday)
        assertEquals("4,000.00", filled("20,000"))
        // 4,000 and 1,000 of pay, with 3,500 due before the next payday.
        bill(payday.plusDays(3), 3_500_00)
        assertEquals("1,500.00", filled("1,000"))
        // With the amount still to be typed it is all there is.
        assertEquals("4,000.00", filled(""))
        // Pay for no payday ends nothing.
        assertNull(store.snapshot().unusedFor(form("1,000", "").draft, null, emptyMap(), payday))
    }

    @Test
    fun theSetupPlansWhatToSaveEachPayday() {
        val today = payday.minusDays(8)
        val asked = store.snapshot().toSetupPay()
        assertEquals("", asked.savings)
        asked.copy(usualPay = "20,000", savings = "2,000").savePayday(store, today)
        assertEquals(2_000_00L, store.snapshot().savingsGoal()?.goal?.perPayday)
        assertThrows(IllegalArgumentException::class.java) {
            asked.copy(usualPay = "20,000", savings = "20,001").savePayday(store, today)
        }
        // Emptied again, the goal stays without a plan.
        store.snapshot().toSetupPay().copy(savings = "").savePayday(store, today)
        assertNull(store.snapshot().goals().single().goal.perPayday)
    }
}
