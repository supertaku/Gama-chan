package com.supertaku.gamachan.mascot

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.addAccount
import com.supertaku.gamachan.data.saveGoal
import com.supertaku.gamachan.data.setBudget
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.log.readLog
import com.supertaku.gamachan.log.save
import com.supertaku.gamachan.mascot.MascotBook.Companion.TODAY
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What he notices, when he keeps it to himself, and how he says it. TODAY is a Thursday, the 7th. */
@RunWith(RobolectricTestRunner::class)
class NoticesTest {

    private lateinit var test: MascotBook
    private val resources = ApplicationProvider.getApplicationContext<Context>().resources

    @Before
    fun setUp() {
        test = MascotBook(cash = 90_000_00, since = TODAY.minusDays(70))
    }

    @After
    fun close() = test.close()

    private fun log(line: String, date: LocalDate = TODAY) {
        val book = test.book()
        readLog("$line Cash", book.accounts, emptyList(), date, budgets = book.plans.budgets).cards.save(test.store, date)
    }

    private fun all(said: Map<String, Long> = emptyMap(), today: LocalDate = TODAY) = test.book().notices(today, said)

    private inline fun <reified T : Notice> one(today: LocalDate = TODAY): T? = all(today = today).filterIsInstance<T>().singleOrNull()

    private fun words(notice: Notice, jokes: Boolean = true) = Lines(resources, TODAY, jokes, turn = 0).say(notice)

    @Test
    fun withNothingRecordedHeNoticesNothing() {
        assertEquals(emptyList<Notice>(), all())
    }

    @Test
    fun aBudgetIsSaidAtHalfAtMostOfItAndOver() {
        test.store.setBudget(test.account("Food").id, 1_000_00)
        log("- 499 lunch Food")
        assertNull(one<Notice.BudgetUsed>())
        log("- 1 candy Food")
        val half = one<Notice.BudgetUsed>()!!
        assertEquals("Half of Food is gone, with 24 days to go. Be careful!", words(half))
        // Said once, it is not said again until it is at the next.
        val said = mapOf(half.key to TODAY.minusDays(5).toEpochDay())
        assertTrue(all(said).none { it is Notice.BudgetUsed })
        log("- 300 dinner Food")
        val low = all(said).filterIsInstance<Notice.BudgetUsed>().single()
        assertEquals("Food is almost used up: \u20B1200 for 24 more days.", words(low))
        log("- 250 cake Food")
        assertEquals("Food is \u20B150 over. Let's take it slow.", words(one<Notice.BudgetUsed>()!!))
    }

    @Test
    fun aBudgetThatGoesTooFastIsSaidBeforeItIsGone() {
        test.store.setBudget(test.account("Food").id, 1_000_00)
        log("- 400 groceries Food", TODAY.minusDays(3))
        // 400 in 7 days makes it last 17.
        assertEquals(LocalDate.of(2027, 1, 18), one<Notice.BudgetPace>()!!.on)
    }

    @Test
    fun yesterdayAndHabitsLeaveOutFamilyAndHealth() {
        log("- 500 Genshin", TODAY.minusDays(1))
        log("- 900 medicine Health", TODAY.minusDays(1))
        val yesterday = one<Notice.Yesterday>()!!
        assertEquals("I saw Genshin yesterday, \u20B1500. Was it fun?", words(yesterday))
        assertEquals("The most yesterday went to Genshin: \u20B1500.", words(yesterday, jokes = false))

        repeat(3) { log("- 200 Jollibee Food", TODAY.minusDays(it.toLong())) }
        repeat(3) { log("- 300 checkup Health", TODAY.minusDays(it.toLong())) }
        assertEquals("Third Jollibee this week! That's \u20B1600 so far.", words(one<Notice.Habit>()!!))
        // Monday starts again.
        assertNull(one<Notice.Habit>(LocalDate.of(2027, 1, 11)))
    }

    @Test
    fun aWeekdayNeedsSeveralWeeksAndMoreThanOneBigDay() {
        log("- 3000 party Fun", TODAY.minusWeeks(2))
        assertNull(one<Notice.Weekday>())
        for (week in 1L..8L) log("- 500 dinner Food", TODAY.minusWeeks(week))
        assertEquals(DayOfWeek.THURSDAY, one<Notice.Weekday>()!!.day)
        assertEquals("We usually spend more on a Thursday, about \u20B1500.", words(one<Notice.Weekday>()!!))
        assertNull(one<Notice.Weekday>(TODAY.minusDays(1)))
    }

    @Test
    fun daysWithoutSpendingAreCounted() {
        log("- 80 coffee", TODAY.minusDays(2))
        assertNull(one<Notice.NoSpending>())
        assertEquals(2, one<Notice.NoSpending>(TODAY.plusDays(1))!!.days)
        log("- 80 coffee")
        assertNull(one<Notice.NoSpending>())
    }

    @Test
    fun aGoalThatIsNearIsSaidByPaydaysOrByWhatIsLeft() {
        val cash = test.account("Cash").id
        val id = test.store.saveGoal(GoalRow(name = "Laptop", target = 1_000_00, accountId = cash), TODAY)
        assertNull(one<Notice.GoalNear>())
        val book = test.book()
        readLog("+ 850 raffle Laptop", book.accounts, emptyList(), TODAY, goals = book.plans.goals).cards.save(test.store, TODAY)
        assertEquals("Your Laptop is almost there. Only \u20B1150 to go!", words(one<Notice.GoalNear>()!!))
        val goal = test.book().plans.goals.first { it.name == "Laptop" }
        test.store.saveGoal(goal.copy(perPayday = 75_00), TODAY)
        assertEquals("Two more paydays and your Laptop is complete!", words(one<Notice.GoalNear>()!!))
        assertTrue(id != null)
    }

    @Test
    fun whatIsInRandomIsNamedByTheMostOfIt() {
        log("- 500 Genshin")
        log("- 80 coffee")
        assertNull(one<Notice.InRandom>())
        log("- 20 candy")
        assertEquals("\u20B1600 is in Random so far. Most of it is Genshin.", words(one<Notice.InRandom>()!!))
    }

    @Test
    fun moneyLongWithSomeoneIsMentionedOnceAWeek() {
        val ben = test.store.addAccount(AccountKind.OWES_ME, "Ben")
        test.add(Event.Lend(test.account("Cash"), ben, 500_00), TODAY.minusDays(29))
        assertNull(one<Notice.LoanOpen>())
        val tomorrow = TODAY.plusDays(1)
        val loan = one<Notice.LoanOpen>(tomorrow)!!
        assertEquals("Ben still has \u20B1500 of ours.", words(loan))
        val said = mapOf(loan.key to tomorrow.toEpochDay())
        assertTrue(loan in all(said, tomorrow))
        assertFalse(loan in all(said, tomorrow.plusDays(6)))
        assertTrue(loan in all(said, tomorrow.plusDays(7)))
    }

    @Test
    fun theSameThingIsNotSaidTwoDaysInARow() {
        repeat(3) { log("- 200 Jollibee Food", TODAY.minusDays(it.toLong())) }
        val habit = one<Notice.Habit>()!!
        val said = mapOf(habit.key to TODAY.toEpochDay())
        // All day long it stays.
        assertTrue(all(said).any { it.key == habit.key })
        assertFalse(all(said, TODAY.plusDays(1)).any { it.key == habit.key })
        assertTrue(all(said, TODAY.plusDays(2)).any { it.key == habit.key })
    }
}
