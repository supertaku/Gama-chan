package com.supertaku.gamachan.mascot

import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.Undoable
import com.supertaku.gamachan.data.changeCategory
import com.supertaku.gamachan.data.confirmPayday
import com.supertaku.gamachan.data.confirmPlanned
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.data.saveGoal
import com.supertaku.gamachan.data.setAside
import com.supertaku.gamachan.data.setBudget
import com.supertaku.gamachan.data.takeFromGoal
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.mascot.MascotBook.Companion.PAYDAY
import com.supertaku.gamachan.mascot.MascotBook.Companion.TODAY
import java.time.YearMonth
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What he answers to something just saved. The usual spending is 20 a day. */
@RunWith(RobolectricTestRunner::class)
class ReactionTest {

    private var test = MascotBook(cash = 5_000_00).also { it.usualIsTwenty() }

    @After
    fun close() = test.close()

    private fun reaction(vararg changes: Undoable) = test.book().reaction(changes.toList(), TODAY)

    private fun reopen(book: MascotBook) {
        test.close()
        test = book
    }

    @Test
    fun aWantOfThreeUsualDaysIsABigPurchaseAndLessIsNot() {
        assertTrue(reaction(test.spend(59_99, "Shopping")) is Reaction.Logged)

        // 5,000 less 520 before, 59.99 and 60 now, and the cushion of 500, over 8 days.
        assertEquals(
            Reaction.BigPurchase(60_00, "Shopping", perDay = 482_50, payday = PAYDAY),
            reaction(test.spend(60_00, "Shopping")),
        )
        assertTrue(reaction(test.spend(100_00, "Food")) is Reaction.BigPurchase)
        assertTrue(reaction(test.spend(100_00, "Fun")) is Reaction.BigPurchase)
        val card = Event.CardPurchase(test.account("Visa"), test.account("Shopping"), 100_00)
        assertTrue(reaction(test.add(card)) is Reaction.BigPurchase)
    }

    @Test
    fun nothingElseIsEverABigPurchase() {
        listOf("Family", "Health", "Bills", "Transport", "Home").forEach {
            assertEquals(Reaction.Logged(1, 100_00, it), reaction(test.spend(100_00, it)))
        }
        val visa = test.account("Visa")
        val food = test.account("Food")
        val months = Event.InstallmentPurchase(visa, food, 300_00, 3, YearMonth.from(TODAY))
        assertEquals(Reaction.Logged(1), reaction(test.add(months)))
        val ben = test.store.person(AccountKind.I_OWE, "Ben")
        assertEquals(Reaction.Logged(1), reaction(test.add(Event.Borrow(test.account("Cash"), ben, 300_00))))
        assertEquals(Reaction.Logged(1), reaction(test.add(Event.Repay(test.account("Cash"), ben, 100_00))))
        assertEquals(Reaction.LoanDone("Ben"), reaction(test.add(Event.Repay(test.account("Cash"), ben, 200_00))))
    }

    @Test
    fun aPlannedPaymentIsABillWhateverItsCategory() {
        val id = test.plan("Streaming", TODAY, category = "Fun", amount = 300_00)
        val event = Event.Expense(test.account("Cash"), test.account("Fun"), 300_00)
        val paid = test.store.confirmPlanned(id, TODAY, TODAY, event, "", today = TODAY)!!

        assertEquals(Reaction.BillPaid("Streaming", mayJoke = true), reaction(paid))
    }

    @Test
    fun aBigPurchaseNeedsTheUsualSpendingAndSomethingLeft() {
        reopen(MascotBook(cash = 5_000_00, since = TODAY.minusDays(13)))
        test.usualIsTwenty()
        assertTrue(reaction(test.spend(1_000_00)) is Reaction.Logged)

        // It leaves him short, and quiet mode is never without that.
        reopen(MascotBook(cash = 1_500_00))
        test.usualIsTwenty()
        assertTrue(reaction(test.spend(900_00)) is Reaction.Logged)

        // Nothing is usual yet, so nothing is three times it.
        reopen(MascotBook(cash = 5_000_00))
        assertTrue(reaction(test.spend(900_00)) is Reaction.Logged)
    }

    @Test
    fun aRenamedCategoryIsStillAWant() {
        test.store.changeCategory(test.account("Shopping").id, "Ukay", fixed = false)
        assertEquals("Ukay", (reaction(test.spend(100_00, "Ukay")) as Reaction.BigPurchase).category)
    }

    @Test
    fun aRefundOrALoanPaidBackIsMoneyBack() {
        val cash = test.account("Cash")
        assertEquals(
            Reaction.MoneyBack(80_00, mayJoke = true),
            reaction(test.add(Event.Refund(cash, test.account("Shopping"), 80_00))),
        )
        assertEquals(
            Reaction.MoneyBack(80_00, mayJoke = false),
            reaction(test.add(Event.Refund(cash, test.account("Health"), 80_00))),
        )
        val marco = test.store.person(AccountKind.OWES_ME, "Marco")
        assertEquals(Reaction.Logged(1), reaction(test.add(Event.Lend(cash, marco, 500_00))))
        assertEquals(
            Reaction.MoneyBack(500_00, mayJoke = true),
            reaction(test.add(Event.Collect(cash, marco, 500_00))),
        )
    }

    @Test
    fun anExpenseSaysWhatIsLeftOfItsBudget() {
        test.store.setBudget(test.account("Transport").id, 100_00)
        assertEquals(Reaction.Logged(1, 30_00, "Transport", left = 70_00), reaction(test.spend(30_00, "Transport")))
        assertEquals(Reaction.Logged(1, 90_00, "Transport", left = -20_00, low = true), reaction(test.spend(90_00, "Transport")))
        // An entry of another month does not touch this month's budget.
        val old = test.spend(10_00, "Transport", date = TODAY.minusDays(10))
        assertEquals(Reaction.Logged(1, 10_00, "Transport"), reaction(old))
    }

    @Test
    fun aBudgetNearlyUsedUpWorriesHimButNotForHealth() {
        test.store.setBudget(test.account("Transport").id, 100_00)
        assertEquals(Clip.ENTRY_LOGGED, reaction(test.spend(50_00, "Transport"))?.clip)
        assertEquals(Clip.BUDGET_LOW, reaction(test.spend(40_00, "Transport"))?.clip)
        test.store.setBudget(test.account("Health").id, 100_00)
        assertEquals(Clip.ENTRY_LOGGED, reaction(test.spend(90_00, "Health"))?.clip)
    }

    @Test
    fun severalEntriesAreCountedUnlessOneStandsOut() {
        val coffee = test.spend(10_00)
        val jeep = test.spend(13_00, "Transport")
        assertEquals(Reaction.Logged(2), reaction(coffee, jeep))
        val shoes = test.spend(500_00, "Shopping")
        assertEquals("Shopping", (reaction(coffee, jeep, shoes) as Reaction.BigPurchase).category)
    }

    @Test
    fun aChangedEntryIsNotAnswered() {
        val coffee = test.spend(10_00)
        val before = test.store.entry(coffee.id)
        assertNull(reaction(Change(coffee.id, before)))
        assertNull(reaction())
    }

    @Test
    fun aGoalIsReachedOnceByTheMoneyThatFillsIt() {
        val cash = test.account("Cash").id
        val goal = test.store.saveGoal(GoalRow(name = "Laptop", target = 1_000_00))
        assertNull(reaction(test.store.setAside(goal, cash, 999_00, TODAY)))
        assertEquals(
            Reaction.GoalReached("Laptop", 1_000_00),
            reaction(test.store.setAside(goal, cash, 1_00, TODAY)),
        )
        assertNull(reaction(test.store.setAside(goal, cash, 50_00, TODAY)))
        assertNull(reaction(test.store.takeFromGoal(goal, cash, 50_00, TODAY)))
    }

    @Test
    fun savingsOutOfPayCanReachAGoalToo() {
        val goal = test.store.saveGoal(GoalRow(name = "Trip", target = 2_000_00))
        val income = Event.Income(test.account("Cash"), test.account("Salary"), 9_000_00)
        val pay = test.store.confirmPayday(null, TODAY, income, "", TODAY, mapOf(goal to 2_500_00L))!!
        assertEquals(Reaction.GoalReached("Trip", 2_500_00), reaction(pay))
    }
}
