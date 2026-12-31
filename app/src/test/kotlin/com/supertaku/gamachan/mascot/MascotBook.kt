package com.supertaku.gamachan.mascot

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.plan.Repeat
import java.time.LocalDate

/** A database to test his rules on. It is a Thursday, and the next payday is Friday the 15th, in 8 days. */
class MascotBook(
    cash: Long = 5_000_00,
    since: LocalDate = TODAY.minusDays(14),
    schedule: PaySchedule = PaySchedule.DEFAULT,
) {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        GamachanDatabase::class.java,
    ).allowMainThreadQueries().build()

    val store = Store(database)

    init {
        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, cash, forSpending = true),
                NewAccount("Visa", AccountKind.CREDIT_CARD, 0, forSpending = false),
            ),
            schedule,
            since,
        )
    }

    fun close() = database.close()

    fun book(): Book = store.snapshot()

    fun account(name: String) = store.accounts().first { it.name == name }.let { Account(it.id, it.kind) }

    fun add(event: Event, date: LocalDate = TODAY) = Change(store.add(date, event, today = date).id)

    fun spend(amount: Long, category: String = "Food", date: LocalDate = TODAY) =
        add(Event.Expense(account("Cash"), account(category), amount), date)

    /**
     * Two days of 260 in the 14 before today. The highest day is left out of the usual spending, so 260 over
     * 13 days makes it 20 a day, or 160 until payday. Safe to spend is the cash less 1,020.
     */
    fun usualIsTwenty() {
        spend(260_00, date = TODAY.minusDays(3))
        spend(260_00, date = TODAY.minusDays(5))
    }

    fun plan(name: String, due: LocalDate, category: String = "Bills", amount: Long = 100_00): Long =
        store.savePlanned(
            PlannedRow(
                name = name,
                amount = amount,
                firstDue = due.toEpochDay(),
                repeats = Repeat.ONCE.code,
                accountId = account("Cash").id,
                categoryId = account(category).id,
            ),
        )

    companion object {
        val TODAY: LocalDate = LocalDate.of(2027, 1, 7)
        val PAYDAY: LocalDate = LocalDate.of(2027, 1, 15)
    }
}
