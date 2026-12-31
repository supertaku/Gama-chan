package com.supertaku.gamachan.goals

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.changePayday
import com.supertaku.gamachan.data.changeSchedule
import com.supertaku.gamachan.data.confirmPayday
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.saveGoal
import com.supertaku.gamachan.data.setAside
import com.supertaku.gamachan.data.skipGoal
import com.supertaku.gamachan.data.takeFromGoal
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** How many paydays gave to a goal, and which paydays one can start on. */
@RunWith(RobolectricTestRunner::class)
class GoalStepsTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    private val today = date(1, 7)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java).allowMainThreadQueries().build()
        store = Store(database)
        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, 20_000_00, forSpending = true),
                NewAccount("BDO", AccountKind.BANK, 5_000_00, forSpending = false),
            ),
            PaySchedule.DEFAULT,
            today,
        )
    }

    @After
    fun close() = database.close()

    private fun date(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun account(name: String) = store.accounts().first { it.name == name }.let { Account(it.id, it.kind) }

    private fun goal(target: Long = 9_000_00, each: Long? = 500_00) =
        store.saveGoal(GoalRow(name = "Trip", target = target, perPayday = each), today)

    private fun steps(id: Long, on: LocalDate = today): GoalSteps? {
        val book = store.snapshot()
        val state = book.goals().first { it.goal.id == id }
        return book.stepsOf(state, book.outlook(state.goal, on))
    }

    private fun payday(day: LocalDate, goals: Map<Long, Long>, scheduled: LocalDate = day) = store.confirmPayday(
        scheduled, day, Event.Income(account("Cash"), account("Salary"), 10_000_00), "", day, goals,
    )

    @Test
    fun aNewGoalHasNoneOfAllItsPaydays() = assertEquals(GoalSteps(0, 18), steps(goal()))

    @Test
    fun eachPaydayThatGaveIsOne() {
        val id = goal()
        payday(date(1, 15), mapOf(id to 500_00L))
        assertEquals(GoalSteps(1, 18), steps(id, date(1, 15)))
        payday(date(1, 29), mapOf(id to 500_00L))
        assertEquals(GoalSteps(2, 18), steps(id, date(1, 29)))
    }

    @Test
    fun givingMoreMakesFewerAndPassingOneOverDoesNotCount() {
        val id = goal()
        payday(date(1, 15), mapOf(id to 1_000_00L))
        assertEquals(GoalSteps(1, 17), steps(id, date(1, 15)))
        store.skipGoal(id, date(1, 29))
        assertEquals(GoalSteps(1, 17), steps(id, date(1, 29)))
        // Taking money back is no payday.
        store.takeFromGoal(id, account("Cash").id, 500_00, date(1, 30))
        assertEquals(1, steps(id, date(1, 30))?.done)
    }

    @Test
    fun withoutAnAmountNeededOrAPlanThereAreNone() {
        assertNull(steps(goal(target = 0)))
        val loose = goal(each = null)
        store.setAside(loose, account("Cash").id, 100_00, today)
        assertNull(steps(loose))
    }

    @Test
    fun aGoalStartsOnAComingPaydayOnly() {
        val choices = store.snapshot().startChoices(today)
        assertEquals(listOf(date(1, 15), date(1, 29), date(2, 15)), choices.take(3).map { it.date })
        assertEquals(true, choices.all { it.date > today && it.date <= today.plusYears(1).plusDays(31) })

        // A payday that was moved is offered on its new day.
        store.changePayday(date(1, 15), date(1, 14))
        assertEquals(date(1, 14), store.snapshot().startChoices(today).first().date)
        payday(date(1, 14), emptyMap(), scheduled = date(1, 15))
        assertEquals(date(1, 29), store.snapshot().startChoices(date(1, 14)).first().date)
    }

    @Test
    fun withoutAPaydayThereIsNothingToStartOn() {
        store.changeSchedule(PaySchedule.Irregular(emptySet()), today)
        assertEquals(emptyList<Any>(), store.snapshot().startChoices(today))
    }
}
