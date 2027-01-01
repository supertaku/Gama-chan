package com.supertaku.gamachan.goals

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.addAccount
import com.supertaku.gamachan.data.changeSchedule
import com.supertaku.gamachan.data.confirmPayday
import com.supertaku.gamachan.data.deleteGoal
import com.supertaku.gamachan.data.finishGoal
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.saveGoal
import com.supertaku.gamachan.data.setAside
import com.supertaku.gamachan.data.skipGoal
import com.supertaku.gamachan.data.takeFromGoal
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.engine.safeToSpendParts
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.toDraft
import com.supertaku.gamachan.plan.SpendingMove
import com.supertaku.gamachan.plan.budget
import com.supertaku.gamachan.plan.centavos
import com.supertaku.gamachan.plan.goalShares
import com.supertaku.gamachan.plan.payDraft
import com.supertaku.gamachan.plan.safeAfterPay
import com.supertaku.gamachan.plan.savePay
import com.supertaku.gamachan.plan.spendingAfter
import com.supertaku.gamachan.plan.typed
import com.supertaku.gamachan.plan.usualSpending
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

    private fun goal(each: Long? = null, by: LocalDate? = null, name: String = "Emergency fund") =
        store.saveGoal(
            GoalRow(name = name, target = 10_000_00, perPayday = each, wantedBy = by?.toEpochDay()),
            today,
        )

    private fun dues(on: LocalDate, last: LocalDate) =
        store.snapshot().goalDues(on, last).map { it.date to it.amount }

    private fun state(id: Long) = store.snapshot().goals().first { it.goal.id == id }

    private fun setAside(id: Long, amount: Long, from: Account = cash, on: LocalDate = today) =
        store.setAside(id, from.id, amount, on)

    private fun refused(action: () -> Unit) = assertThrows(IllegalArgumentException::class.java) { action() }.message

    @Test
    fun theJarIsFullOnlyWhenAllIsThere() {
        assertEquals(listOf(0, 1, 1, 5, 9, 10, 10), listOf(0f, 0.001f, 0.19f, 0.5f, 0.999f, 1f, 1.4f).map { jarLevel(it) })
    }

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
    fun aGoalComesRoundEachPaydayAndIsTakenOffOnceThePayIsIn() {
        val id = goal(each = 1_000_00)
        // Friday the 15th, and Friday the 29th as the 31st is a Sunday.
        assertEquals(listOf(date(1, 15) to 1_000_00L, date(1, 29) to 1_000_00L), dues(today, date(1, 31)))
        assertEquals(free, safe())

        // Paid a week early, so there is money to set aside now.
        payday()
        assertEquals(free + 15_000_00 - 1_000_00, safe())
        // Set aside, it stays off, and the next one is the payday after.
        setAside(id, 1_000_00)
        assertEquals(free + 15_000_00 - 1_000_00, safe())
        assertEquals(listOf(date(1, 29) to 1_000_00L), dues(today, date(1, 31)))
    }

    @Test
    fun payIsOfferedWithItsGoalsAndWhatIsLeftAfterThem() {
        val planned = goal(each = 1_000_00)
        val free = store.saveGoal(GoalRow(name = "Trip", target = 0), today)
        val book = store.snapshot()

        val shares = book.goalShares(today, date(1, 15))
        // One without a plan is offered empty.
        assertEquals(mapOf(planned to "1,000", free to ""), shares.typed())
        assertEquals(mapOf(planned to 1_000_00L, free to 0L), shares.typed().centavos())

        val pay = book.payDraft(today).copy(amount = "15000", accountId = cash.id)
        val after = book.safeAfterPay(pay, date(1, 15), shares.typed().centavos(), today) as SafeToSpend.Enough
        assertEquals(this.free + 15_000_00 - 1_000_00, after.amount)
        // Only looked at: nothing was saved.
        assertEquals(this.free, safe())
    }

    @Test
    fun payIntoSavingsOnlyGrowsSafeToSpendByWhatMovesOn() {
        // Pay that used to go to Cash from there is what is offered.
        val gcash = store.addAccount(AccountKind.EWALLET, "GCash", forSpending = true)
        store.add(today, Event.Transfer(bank, gcash, 100_00), today = today)
        val book = store.snapshot()
        val before = safe()
        assertEquals("GCash", book.usualSpending(bank.id)?.name)
        // One for spending has nothing to move on.
        assertEquals(emptyList<Any>(), book.spendingAfter(cash.id))

        val payday = date(1, 15)
        val pay = book.payDraft(today).copy(amount = "15000", accountId = bank.id)
        fun after(move: SpendingMove) =
            (book.safeAfterPay(pay, payday, emptyMap(), today, move) as SafeToSpend.Enough).amount
        assertEquals(before, after(SpendingMove()))
        assertEquals(before + 6_000_00, after(SpendingMove("6000")))

        val form = Form.Sweldo(payday.toEpochDay(), pay, move = SpendingMove("6000", cash.id))
        val changes = store.together { savePay(store, form, today) }
        assertEquals(2, changes.size)
        assertEquals(before + 6_000_00, safe())
        assertEquals(20_000_00L, store.ledger().balance(cash))
        // One Undo takes both back.
        store.takeBack(changes, today)
        assertEquals(before, safe())
        assertEquals(14_000_00L, store.ledger().balance(cash))
    }

    @Test
    fun withADateTheRestIsSpreadOverThePaydaysToCome() {
        val id = goal(by = date(3, 1))
        // 10,000 over the 15th and 29th of January, the 15th and 26th of February.
        assertEquals(List(4) { 2_500_00L }, dues(today, date(3, 1)).map { it.second })

        // Less than its share: the other three make up for it, in whole pesos.
        setAside(id, 1_000_00, on = date(1, 15))
        assertEquals(listOf(3_000_00L, 3_000_00L, 3_000_00L), dues(date(1, 15), date(3, 1)).map { it.second })
        store.skipGoal(id, date(1, 29))
        assertEquals(listOf(4_500_00L, 4_500_00L), dues(date(1, 29), date(3, 1)).map { it.second })
    }

    @Test
    fun missedPaydaysNeverPileUp() {
        val id = goal(each = 1_000_00)

        val waiting = store.snapshot().goalDues(date(2, 1), date(2, 1)).single()
        assertEquals(date(1, 29) to 1_000_00L, waiting.date to waiting.amount)
        assertEquals(listOf(date(1, 15), date(1, 31)), waiting.covers)
        // Neither pay was confirmed, so there is nothing yet to set it aside from.
        assertEquals(false, waiting.ready)

        store.skipGoal(id, date(2, 1))
        assertEquals(listOf(date(2, 15) to 1_000_00L), dues(date(2, 1), date(2, 20)))
    }

    @Test
    fun theLastShareIsOnlyWhatIsStillNeeded() {
        val id = goal(each = 6_000_00)
        assertEquals(listOf(6_000_00L, 4_000_00L), dues(today, date(6, 30)).map { it.second })

        setAside(id, 10_000_00)
        assertEquals(emptyList<Any>(), dues(today, date(6, 30)))
    }

    @Test
    fun aNewPlanDoesNotAskForAPaydayAlreadyPaid() {
        payday()
        goal(each = 1_000_00)

        assertEquals(listOf(date(1, 29)), dues(today, date(1, 31)).map { it.first })
    }

    @Test
    fun theFormSaysTheAmountForADateAndTheDateForAnAmount() {
        val book = store.snapshot()
        fun by(day: LocalDate) = book.outlook(GoalDraft(target = "10,000", wantedBy = day.toEpochDay()), today)
        fun each(amount: String, target: String = "10,000") = book.outlook(GoalDraft(target = target, perPayday = amount), today)

        assertEquals(Outlook(2_500_00, 4, date(3, 1)), by(date(3, 1)))
        assertEquals(Outlook(2_500_00, 4, date(2, 26)), each("2,500"))
        // With odd centavos it is rounded up to a whole peso, or the last payday would fall short.
        assertEquals(3_334_00L, by(date(2, 16))?.each)
        assertNull(each("0"))
        assertNull(each("0.01", target = "10,000,000"))
    }

    @Test
    fun savingsWithoutAnEndGoOn() {
        val id = store.saveGoal(GoalRow(name = "Savings", target = 0, perPayday = 500_00), today)
        setAside(id, 500_00)

        assertNull(state(id).toGo)
        assertNull(state(id).reached)
        assertEquals(500_00L, dues(today, date(1, 15)).single().second)
    }

    @Test
    fun moneyInAnAccountNotForSpendingWasNeverCounted() {
        setAside(goal(), 1_000_00, from = bank)

        assertEquals(free, safe())
    }

    private fun transfer(amount: String, goalId: Long?) = EntryDraft(
        date = today.toEpochDay(),
        type = EntryType.TRANSFER,
        amount = amount,
        accountId = cash.id,
        toId = bank.id,
        goalId = goalId,
        keepsGoal = true,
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
            "This moved money for a bill or a goal, so it has to stay the same kind of entry.",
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
            "Only ₱1,000 is set aside there for this goal.",
            refused { store.takeFromGoal(id, cash.id, 1_000_01, today) },
        )
        assertEquals(
            "Only ₱0 is set aside there for this goal.",
            refused { store.takeFromGoal(id, bank.id, 1, today) },
        )
        refused { store.takeFromGoal(other, cash.id, 1, today) }
        refused { store.setAside(id, cash.id, 0, today) }
        refused { store.setAside(id, account("Visa").id, 1, today) }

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
        val id = goal(each = 2_000_00)
        setAside(id, 1_000_00)

        store.finishGoal(id, today)
        assertEquals(free, safe())
        assertEquals("That goal is finished. Open it again first.", refused { setAside(id, 1_00) })

        // Changing its name does not open it.
        store.saveGoal(state(id).goal.copy(name = "Done"), today)
        assertEquals(false, state(id).open)

        store.finishGoal(id, null, date(2, 1))
        assertEquals(free - 1_000_00, safe())
        // The paydays that passed in between were not missed.
        assertEquals(listOf(date(2, 15)), dues(date(2, 1), date(2, 20)).map { it.first })
    }

    @Test
    fun removingAGoalFreesItsMoneyAndKeepsItsEntries() {
        val id = goal()
        setAside(id, 1_000_00)
        transfer("400", id).save(store, today)

        store.deleteGoal(id)

        assertEquals(emptyList<Any>(), store.plans().goals)
        assertEquals(emptyList<Any>(), store.plans().goalMoves)
        assertEquals(13_600_00L, store.ledger().balance(cash))
        assertEquals(free - 400_00, safe())
    }

    @Test
    fun aGoalNeedsANameAndOnePlanAtMost() {
        val draft = GoalDraft(name = "Trip", target = "5,000", accountId = bank.id)
        assertEquals(GoalRow(name = "Trip", target = 5_000_00, accountId = bank.id), draft.toRow())
        assertEquals("Choose the account it is kept in.", refused { draft.copy(accountId = null).toRow() })
        assertEquals(draft.copy(id = 1, target = "5,000"), GoalRow(1, "Trip", 5_000_00, accountId = bank.id).toDraft())
        assertEquals(500_00L, draft.copy(perPayday = "500").toRow().perPayday)
        // A date is what counts when there is one.
        val dated = draft.copy(perPayday = "500", wantedBy = date(3, 1).toEpochDay()).toRow()
        assertEquals(null to date(3, 1).toEpochDay(), dated.perPayday to dated.wantedBy)

        assertEquals("Give it a name.", refused { store.saveGoal(draft.copy(name = " ").toRow(), today) })
        assertEquals("Type the amount like 1,250.50.", refused { draft.copy(target = "abc").toRow() })
        assertEquals(
            "Type how much you need, or leave the date out.",
            refused { store.saveGoal(draft.copy(target = "", wantedBy = date(3, 1).toEpochDay()).toRow(), today) },
        )
        refused { store.saveGoal(GoalRow(name = "Trip", target = 1, perPayday = 1, wantedBy = 99_999), today) }
        assertEquals(emptyList<Any>(), store.plans().goals)
    }

    @Test
    fun theMoneyFormStartsFromTheNextShareOrWhatIsThere() {
        val id = goal(each = 800_00)
        assertEquals("800", store.snapshot().goalMoneyDraft(state(id), GoalWay.SET_ASIDE, today).amount)
        // Two accounts could hold it, so none is picked.
        assertNull(store.snapshot().goalMoneyDraft(state(id), GoalWay.SET_ASIDE, today).accountId)

        setAside(id, 300_00)
        // Now there is one it was set aside in before.
        assertEquals(cash.id, store.snapshot().goalMoneyDraft(state(id), GoalWay.SET_ASIDE, today).accountId)
        val back = store.snapshot().goalMoneyDraft(state(id), GoalWay.TRANSFER, today)
        assertEquals("" to cash.id, back.amount to back.accountId)
        assertThrows(IllegalArgumentException::class.java) { back.copy(amount = "300").save(store, today) }

        // To the account it is in already, it is only no longer set aside.
        back.copy(amount = "300", toId = cash.id).save(store, today)
        assertEquals(0L, state(id).saved)
        assertEquals(free, safe())
    }

    @Test
    fun goalMoneyIsTransferredToAnAccount() {
        val id = goal()
        setAside(id, 1_000_00, from = bank)
        val draft = store.snapshot().goalMoneyDraft(state(id), GoalWay.TRANSFER, today)
        assertThrows(IllegalArgumentException::class.java) { draft.copy(amount = "1,001", toId = cash.id).save(store, today) }

        val done = draft.copy(amount = "400", toId = cash.id).save(store, today)
        assertEquals(mapOf(bank.id to 600_00L), state(id).held)
        // It came from savings into an account for spending.
        assertEquals(free + 400_00, safe())
        val entry = store.snapshot().entries.maxBy { it.transaction.id }
        assertTrue(entry.transaction.event is Event.Transfer)

        // The goal follows when the transfer is changed, and when that is undone.
        val saved = checkNotNull(entry.toDraft()).copy(amount = "500").save(store, today)
        assertEquals(mapOf(bank.id to 500_00L), state(id).held)
        store.takeBack(saved, today)
        assertEquals(mapOf(bank.id to 600_00L), state(id).held)
        store.takeBack(listOf(done), today)
        assertEquals(1_000_00L to free, state(id).saved to safe())
    }

    @Test
    fun goalMoneyIsTransferredToAnotherGoal() {
        val from = goal()
        val near = store.saveGoal(GoalRow(name = "Laptop", target = 30_000_00, accountId = bank.id), today)
        val far = store.saveGoal(GoalRow(name = "Trip", target = 30_000_00, accountId = cash.id), today)
        setAside(from, 1_000_00, from = bank)
        val entries = store.snapshot().entries.size
        val draft = store.snapshot().goalMoneyDraft(state(from), GoalWay.TRANSFER, today).copy(amount = "300")

        // Kept in the same account, no money moves.
        val same = draft.copy(toGoalId = near).save(store, today)
        assertEquals(listOf(mapOf(bank.id to 700_00L), mapOf(bank.id to 300_00L)), listOf(state(from).held, state(near).held))
        assertEquals(entries, store.snapshot().entries.size)
        store.takeBack(listOf(same), today)
        assertEquals(1_000_00L to 0L, state(from).saved to state(near).saved)

        // Kept in another one, it is a transfer too, and it stays out of safe to spend.
        val other = draft.copy(toGoalId = far).save(store, today)
        assertEquals(listOf(mapOf(bank.id to 700_00L), mapOf(cash.id to 300_00L)), listOf(state(from).held, state(far).held))
        assertEquals(free, safe())
        val entry = store.snapshot().entries.maxBy { it.transaction.id }
        checkNotNull(entry.toDraft()).copy(amount = "500").save(store, today)
        assertEquals(500_00L to 500_00L, state(from).saved to state(far).saved)
        store.takeBack(listOf(other), today)
        assertEquals(1_000_00L to 0L, state(from).saved to state(far).saved)
    }

    @Test
    fun aTransferOfGoalMoneyUsesItUnlessItIsKept() {
        val id = goal()
        setAside(id, 1_000_00)
        transfer("400", id).copy(keepsGoal = false).save(store, today)
        assertEquals(mapOf(cash.id to 600_00L), state(id).held)
    }

    private fun payday(goals: Map<Long, Long> = emptyMap(), scheduled: LocalDate? = date(1, 15)): Change =
        store.confirmPayday(
            scheduled,
            today,
            Event.Income(cash, account("Salary"), 15_000_00),
            "",
            today,
            goals,
        )!!

    @Test
    fun payAndGoalsAreSavedTogetherAndUndoTakesBackAllOfIt() {
        val fund = goal(each = 1_000_00)
        val trip = goal(each = 500_00, name = "Trip")
        val before = safe()

        // The trip gets nothing this one time.
        val pay = payday(mapOf(fund to 2_000_00L, trip to 0L))

        assertEquals(mapOf(cash.id to 2_000_00L), state(fund).held)
        assertEquals(emptyMap<Long, Long>(), state(trip).held)
        assertEquals(before + 15_000_00 - 2_000_00, safe())
        assertEquals(List(2) { date(1, 29) }, dues(today, date(1, 31)).map { it.first })

        store.takeBack(listOf(pay), today)

        assertEquals(before, safe())
        assertEquals(emptyList<Any>(), store.plans().goalMoves)
        assertEquals(emptyList<Any>(), store.plans().goalPaydays)
        assertEquals(emptyList<Any>(), store.plans().paydays.filter { it.transactionId != null })
        assertEquals(listOf(date(1, 15), date(1, 15)), dues(today, date(1, 15)).map { it.first })
    }

    @Test
    fun goalsCannotTakeMoreThanThePay() {
        val id = goal()

        assertEquals("What you set aside is ₱1 more than the pay.", refused { payday(mapOf(id to 15_001_00L)) })
        assertEquals(3, store.ledger().transactions.size)
    }

    @Test
    fun payWithNoPaydayOfItsOwnCanFillGoalsToo() {
        store.changeSchedule(PaySchedule.Irregular(emptySet()), today)
        val id = goal(each = 1_000_00)

        payday(mapOf(id to 1_000_00L), scheduled = null)

        assertEquals(1_000_00L, state(id).saved)
        assertEquals(emptyList<Any>(), store.plans().paydays)
    }

    @Test
    fun savingsFollowPayMovedToAnotherAccount() {
        val id = goal()
        val pay = payday(mapOf(id to 2_000_00L))

        store.edit(pay.id, today, Event.Income(bank, account("Salary"), 15_000_00), "", today)
        assertEquals(mapOf(bank.id to 2_000_00L), state(id).held)
        assertEquals(free, safe())

        // Once some of it is used, the pay cannot be removed from under it.
        store.takeFromGoal(id, bank.id, 500_00, today)
        refused { store.delete(pay.id) }
        assertEquals(1_500_00L, state(id).saved)
    }

    @Test
    fun aGoalSaysTheSameBeforeAndAfterItIsSaved() {
        val draft = GoalDraft(name = "MacBook", target = "250,000", wantedBy = date(12, 1).toEpochDay(), accountId = bank.id)
        val typed = store.snapshot().outlook(draft, today)
        store.saveGoal(draft.toRow(), today)

        val book = store.snapshot()
        assertEquals(typed, book.outlook(book.plans.goals.single(), today))
        assertEquals(typed?.each, dues(today, date(1, 31)).first().second)
    }

    @Test
    fun nothingIsAskedBeforeAGoalStarts() {
        val trip = GoalDraft(name = "Trip", target = "10,000", perPayday = "1,000", starts = date(2, 1).toEpochDay(), accountId = bank.id)
        store.saveGoal(trip.toRow(), today)

        assertEquals(emptyList<Any>(), dues(today, date(1, 31)))
        assertEquals(1_000_00L, dues(today, date(2, 28)).first().second)
        assertTrue(dues(today, date(2, 28)).first().first >= date(2, 1))
    }
}
