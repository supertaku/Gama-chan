package com.supertaku.gamachan.ui

import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.Undoable
import com.supertaku.gamachan.data.confirmPlanned
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.data.saveGoal
import com.supertaku.gamachan.data.setAside
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.mascot.MascotBook
import com.supertaku.gamachan.mascot.MascotBook.Companion.TODAY
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What a save sounds like. */
@RunWith(RobolectricTestRunner::class)
class SavedSoundTest {
    private val test = MascotBook()

    @After
    fun close() = test.close()

    private fun sound(vararg changes: Undoable) = test.book().savedSound(changes.toList(), TODAY)

    @Test
    fun anEntryIsTheCoin() {
        assertEquals(Sound.SAVED, sound(test.spend(80_00)))
    }

    @Test
    fun aBillThatIsPaidIsAReceipt() {
        val id = test.plan("Internet", TODAY, amount = 300_00)
        val event = Event.Expense(test.account("Cash"), test.account("Bills"), 300_00)
        assertEquals(Sound.BILL, sound(test.store.confirmPlanned(id, TODAY, TODAY, event, "", today = TODAY)!!))
    }

    @Test
    fun moneySetAsideIsMoneyAndTheLastOfItATrophy() {
        val cash = test.account("Cash").id
        val goal = test.store.saveGoal(GoalRow(name = "Laptop", target = 1_000_00))
        assertEquals(Sound.MONEY, sound(test.store.setAside(goal, cash, 400_00, TODAY)))
        assertEquals(Sound.GOAL, sound(test.store.setAside(goal, cash, 600_00, TODAY)))
    }

    @Test
    fun collectingIsMoneyUntilTheLoanIsPaidOff() {
        val cash = test.account("Cash")
        val marco = test.store.person(AccountKind.OWES_ME, "Marco")
        test.add(Event.Lend(cash, marco, 500_00))
        assertEquals(Sound.MONEY, sound(test.add(Event.Collect(cash, marco, 200_00))))
        assertEquals(Sound.LOAN, sound(test.add(Event.Collect(cash, marco, 300_00))))
    }
}
