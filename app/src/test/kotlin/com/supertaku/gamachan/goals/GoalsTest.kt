package com.supertaku.gamachan.goals

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.engine.safeToSpendParts
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.plan.SplitDraft
import com.supertaku.gamachan.plan.budget
import com.supertaku.gamachan.plan.startSplit
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Goal money is taken off safe to spend once, and nothing but an entry ever moves money. */
@RunWith(RobolectricTestRunner::class)
class GoalsTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    /** A Thursday. The next payday is Friday the 15th. */
    private val today = LocalDate.of(2027, 1, 7)

    /** 14,000 in cash, less 1,500 on the card and the cushion of 500. */
    private val free = 12_000_00L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = Store(database)
        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, 14_000_00, forSpending = true),
                NewAccount("BDO", AccountKind.BANK, 5_000_00, forSpending = false),
                NewAccount("Visa", AccountKind.CREDIT_CARD, 1_500_00, forSpending = false),
            ),
            PaySchedule.DEFAULT,
            today,
        )
    }

    @After
    fun close() = database.close()

    private fun date(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun account(name: String) = store.accounts().first { it.name == name }.let { Account(it.id, it.kind) }

    private val cash get() = account("Cash")
    private val bank get() = account("BDO")

    private fun safe(): Long {
        val book = store.snapshot()
        return (book.ledger.safeToSpend(book.budget(today), today) as SafeToSpend.Enough).amount
    }

    private fun goal(planned: Long? = null, by: LocalDate? = null, name: String = "Emergency fund") =
        store.saveGoal(
            GoalRow(name = name, target = 10_000_00, plannedAmount = planned, plannedDate = by?.toEpochDay()),
        )

    private fun state(id: Long) = store.snapshot().goals().first { it.goal.id == id }

    private fun setAside(id: Long, amount: Long, from: Account = cash) = store.setAside(id, from.id, amount, today)

    private fun refused(action: () -> Unit) = assertThrows(IllegalArgumentException::class.java) { action() }.message

    @Test
    fun moneySetAsideIsTakenOffOnceAndStaysWhereItIs() {
        val id = goal()
        assertEquals(free, safe())

        setAside(id, 1_000_00)

        assertEquals(free - 1_000_00, safe())
        assertEquals(14_000_00L, store.ledger().balance(cash))
        assertEquals(3, store.ledger().transactions.size)
        val book = store.snapshot()
        assertEquals(1_000_00L, book.ledger.safeToSpendParts(book.budget(today), today)?.goals)
        assertEquals(1_000_00L, state(id).saved)
        assertEquals(9_000_00L, state(id).toGo)
    }

    @Test
    fun whatIsPlannedIsReplacedByWhatIsSetAside() {
        val id = goal(planned = 1_000_00, by = date(1, 14))
        assertEquals(free - 1_000_00, safe())

        // Part of it, then the rest: the total held back does not move.
        setAside(id, 400_00)
        assertEquals(600_00L, state(id).stillPlanned)
        assertEquals(free - 1_000_00, safe())
        setAside(id, 600_00)
        assertEquals(0L, state(id).stillPlanned)
        assertEquals(free - 1_000_00, safe())

        // Only what is beyond the plan is taken off besides.
        setAside(id, 100_00)
        assertEquals(free - 1_100_00, safe())

        // Taken back, the plan is open again.
        store.takeFromGoal(id, cash.id, 1_100_00, today)
        assertEquals(1_000_00L, state(id).stillPlanned)
        assertEquals(free - 1_000_00, safe())
    }

    @Test
    fun aPlanForPaydayOrLaterIsNotTakenOffYet() {
        goal(planned = 1_000_00, by = date(1, 15))

        assertEquals(free, safe())
    }

    @Test
    fun anotherPlanCountsOnlyWhatIsSetAsideAfterIt() {
        val id = goal(planned = 1_000_00, by = date(1, 14))
        setAside(id, 1_000_00)

        store.saveGoal(state(id).goal.copy(name = "Rainy days"))
        assertEquals(0L, state(id).stillPlanned)

        store.saveGoal(state(id).goal.copy(plannedAmount = 500_00))
        assertEquals(500_00L, state(id).stillPlanned)
        assertEquals("Rainy days", state(id).goal.name)
        assertEquals(1_000_00L, state(id).saved)
    }

    @Test
    fun moneyInAnAccountNotForSpendingWasNeverCounted() {
        setAside(goal(), 1_000_00, from = bank)

        assertEquals(free, safe())
    }

    @Test
    fun movingGoalMoneyWithItsTransferKeepsSafeToSpendAndUndoTakesBackBoth() {
        val id = goal()
        setAside(id, 1_000_00)

        val change = store.moveGoalMoney(id, cash.id, bank.id, 1_000_00, record = true, today = today)

        assertEquals(13_000_00L, store.ledger().balance(cash))
        assertEquals(6_000_00L, store.ledger().balance(bank))
        assertEquals(mapOf(bank.id to 1_000_00L), state(id).held)
        assertEquals(free - 1_000_00, safe())

        store.takeBack(listOf(change), today)

        assertEquals(14_000_00L, store.ledger().balance(cash))
        assertEquals(mapOf(cash.id to 1_000_00L), state(id).held)
        assertEquals(free - 1_000_00, safe())
    }

    @Test
    fun aTransferAlreadyRecordedCanBeSaidToBeTheGoalsMoney() {
        val id = goal()
        setAside(id, 1_000_00)
        store.add(today, Event.Transfer(cash, bank, 1_000_00), today = today)
        // Until then the goal keeps its hold on the cash that is left.
        assertEquals(free - 2_000_00, safe())

        store.moveGoalMoney(id, cash.id, bank.id, 1_000_00, record = false, today = today)

        assertEquals(free - 1_000_00, safe())
        assertEquals(4, store.ledger().transactions.size)
    }

    private fun transfer(amount: String, goalId: Long?) = EntryDraft(
        date = today.toEpochDay(),
        type = EntryType.TRANSFER,
        amount = amount,
        accountId = cash.id,
        toId = bank.id,
        goalId = goalId,
    )

    @Test
    fun aTransferTypedInTheFormTakesTheGoalAlong() {
        val id = goal()
        setAside(id, 1_000_00)

        // More is moved than the goal has there, so only its own money goes with it.
        val saved = transfer("1,500", id).save(store, today).single()
        assertEquals(mapOf(bank.id to 1_000_00L), state(id).held)
        assertEquals(free - 1_500_00, safe())

        // The goal follows when the transfer is changed, and again when that is undone.
        val before = store.entry(saved.id)
        store.edit(saved.id, today, Event.Transfer(cash, bank, 600_00), "", today)
        assertEquals(mapOf(cash.id to 400_00L, bank.id to 600_00L), state(id).held)
        assertEquals(free - 1_000_00, safe())
        store.takeBack(listOf(Change(saved.id, before)), today)
        assertEquals(mapOf(bank.id to 1_000_00L), state(id).held)

        assertEquals(
            "This transfer moved money of a goal, so it has to stay a transfer.",
            refused { store.edit(saved.id, today, Event.Expense(cash, account("Food"), 1_00), "", today) },
        )
    }

    @Test
    fun aGoalNoLongerOfferedDoesNotStopATransfer() {
        val id = goal()

        transfer("100", id).save(store, today)

        assertEquals(emptyMap<Long, Long>(), state(id).held)
        assertEquals(13_900_00L, store.ledger().balance(cash))
    }

    @Test
    fun noMoreCanBeTakenThanIsThere() {
        val id = goal()
        val other = goal(name = "Laptop")
        setAside(id, 1_000_00)

        assertEquals(
            "Only ₱1,000.00 is set aside there for this goal.",
            refused { store.takeFromGoal(id, cash.id, 1_000_01, today) },
        )
        assertEquals(
            "Only ₱0.00 is set aside there for this goal.",
            refused { store.takeFromGoal(id, bank.id, 1, today) },
        )
        refused { store.takeFromGoal(other, cash.id, 1, today) }
        refused { store.moveGoalMoney(id, cash.id, bank.id, 1_000_01, record = true, today = today) }
        refused { store.setAside(id, cash.id, 0, today) }
        refused { store.setAside(id, account("Visa").id, 1, today) }

        // The transfer of a refused move is not left behind.
        assertEquals(3, store.ledger().transactions.size)
        assertEquals(1_000_00L, state(id).saved)
    }

    @Test
    fun settingAsideIsUndoneUnlessTheMoneyWasTakenSince() {
        val id = goal()
        val first = setAside(id, 1_000_00)
        store.takeBack(listOf(first), today)
        assertEquals(free, safe())

        val second = setAside(id, 1_000_00)
        store.takeFromGoal(id, cash.id, 300_00, today)
        refused { store.takeBack(listOf(second), today) }

        assertEquals(700_00L, state(id).saved)
    }

    @Test
    fun aFinishedGoalHoldsNothingUntilItIsOpenedAgain() {
        val id = goal(planned = 2_000_00, by = date(1, 14))
        setAside(id, 1_000_00)

        store.finishGoal(id, today)
        assertEquals(free, safe())
        assertEquals("That goal is finished. Open it again first.", refused { setAside(id, 1_00) })

        // Changing its name does not open it.
        store.saveGoal(state(id).goal.copy(name = "Done"))
        assertEquals(false, state(id).open)

        store.finishGoal(id, null)
        assertEquals(free - 2_000_00, safe())
    }

    @Test
    fun removingAGoalFreesItsMoneyAndKeepsItsEntries() {
        val id = goal()
        setAside(id, 1_000_00)
        store.moveGoalMoney(id, cash.id, bank.id, 400_00, record = true, today = today)

        store.deleteGoal(id)

        assertEquals(emptyList<Any>(), store.plans().goals)
        assertEquals(emptyList<Any>(), store.plans().goalMoves)
        assertEquals(13_600_00L, store.ledger().balance(cash))
        assertEquals(free - 400_00, safe())
    }

    @Test
    fun aGoalNeedsANameATargetAndAWholePlan() {
        val draft = GoalDraft(name = "Trip", target = "5,000", plannedDate = today.toEpochDay())
        assertEquals(GoalRow(name = "Trip", target = 5_000_00), draft.toRow())
        assertEquals(draft.copy(id = 1), GoalRow(1, "Trip", 5_000_00).toDraft(today).copy(target = "5,000"))

        assertEquals("Give it a name.", refused { store.saveGoal(draft.copy(name = " ").toRow()) })
        assertEquals(
            "Type how much you need, more than zero.",
            refused { store.saveGoal(draft.copy(target = "").toRow()) },
        )
        assertEquals("Plan an amount more than zero.", refused { store.saveGoal(draft.copy(planned = true).toRow()) })
        refused { store.saveGoal(GoalRow(name = "Trip", target = 1, plannedAmount = 1)) }
        assertEquals(emptyList<Any>(), store.plans().goals)
    }

    @Test
    fun theMoneyFormStartsFromWhatIsPlannedOrThere() {
        val id = goal(planned = 800_00, by = date(1, 14))
        assertEquals("800.00", store.snapshot().goalMoneyDraft(state(id), GoalWay.SET_ASIDE).amount)
        // Two accounts could hold it, so none is picked.
        assertNull(store.snapshot().goalMoneyDraft(state(id), GoalWay.SET_ASIDE).accountId)

        setAside(id, 300_00)
        val back = store.snapshot().goalMoneyDraft(state(id), GoalWay.TAKE_BACK)
        assertEquals("300.00" to cash.id, back.amount to back.accountId)

        back.save(store, today)
        assertEquals(0L, state(id).saved)
    }

    private fun payday(): Change = store.confirmPayday(
        date(1, 15),
        today,
        Event.Income(cash, account("Salary"), 15_000_00),
        "",
        today,
    )!!

    @Test
    fun savingsFromASplitGoToAGoalAndUndoTakesBackAllOfIt() {
        val id = goal()
        val before = safe()
        val pay = payday()
        val split = SplitDraft(pay.id, 15_000_00, bills = "5,000", savings = "2,000", goalId = id)

        split.save(store)
        // Saved again, it is set aside once.
        split.save(store)

        assertEquals(mapOf(cash.id to 2_000_00L), state(id).held)
        assertEquals(before + 15_000_00 - 2_000_00, safe())
        // The next split starts with the same goal.
        assertEquals(id, store.snapshot().startSplit(99, 15_000_00, today).goalId)

        store.takeBack(listOf(pay), today)

        assertEquals(before, safe())
        assertEquals(emptyList<Any>(), store.plans().goalMoves)
        assertNull(store.plans().split)
        assertEquals(emptyList<Any>(), store.plans().paydays.filter { it.transactionId != null })
    }

    @Test
    fun savingsWithNoGoalStayANote() {
        goal()
        val pay = payday()

        SplitDraft(pay.id, 15_000_00, savings = "2,000").save(store)

        assertEquals(emptyList<Any>(), store.plans().goalMoves)
        assertEquals(2_000_00L, store.plans().split?.savings)
    }

    @Test
    fun savingsFollowPayMovedToAnotherAccount() {
        val id = goal()
        val pay = payday()
        SplitDraft(pay.id, 15_000_00, savings = "2,000", goalId = id).save(store)

        store.edit(pay.id, today, Event.Income(bank, account("Salary"), 15_000_00), "", today)
        assertEquals(mapOf(bank.id to 2_000_00L), state(id).held)
        assertEquals(free, safe())

        // Once some of it is used, the pay cannot be removed from under it.
        store.takeFromGoal(id, bank.id, 500_00, today)
        refused { store.delete(pay.id) }
        assertEquals(1_500_00L, state(id).saved)
    }
}
