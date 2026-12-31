package com.supertaku.gamachan.loans

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.confirmPlanned
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.openAccount
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.data.skipPlanned
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.toDraft
import com.supertaku.gamachan.log.readLog
import com.supertaku.gamachan.log.save
import com.supertaku.gamachan.plan.Confirms
import com.supertaku.gamachan.plan.Repeat
import com.supertaku.gamachan.plan.budget
import com.supertaku.gamachan.plan.offers
import com.supertaku.gamachan.plan.openDues
import com.supertaku.gamachan.plan.payingDraft
import com.supertaku.gamachan.remind.reminding
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Loans from the form and the log bar, to what is saved, what is left and what is planned. */
@RunWith(RobolectricTestRunner::class)
class LoansTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    /** A Thursday. The next payday is Friday the 15th. */
    private val today = LocalDate.of(2027, 1, 7)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = Store(database)
        store.finishSetup(
            listOf(NewAccount("Cash", AccountKind.CASH, 14_000_00, forSpending = true)),
            PaySchedule.DEFAULT,
            today,
        )
    }

    @After
    fun close() = database.close()

    private fun date(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun row(name: String) = store.accounts().first { it.name == name }

    private fun draft(type: EntryType, amount: String, name: String = "Ben") = EntryDraft(
        date = today.toEpochDay(),
        type = type,
        amount = amount,
        accountId = row("Cash").id.takeIf { type.hasAccount },
        newName = name,
    )

    private fun save(draft: EntryDraft): List<Change> = draft.save(store, today)

    private fun refusal(draft: EntryDraft) =
        assertThrows(IllegalArgumentException::class.java) { save(draft) }.message

    private fun lastEvent() = store.ledger().transactions.last().event

    private fun netWorth() = store.ledger().netWorth()

    private fun people() = store.accounts().filter { it.kind.isLoan }

    /** What is left with [name], owed by me unless [kind] says the other way. */
    private fun left(name: String = "Ben", kind: AccountKind = AccountKind.I_OWE): Long =
        store.snapshot().left(people().first { it.name == name && it.kind == kind })

    private fun planRepayment(amount: Long, due: LocalDate, repeats: Repeat = Repeat.MONTHLY, interest: Long? = null) =
        store.savePlanned(
            PlannedRow(
                name = "",
                amount = amount,
                firstDue = due.toEpochDay(),
                repeats = repeats.code,
                accountId = row("Cash").id,
                lenderId = people().first { it.kind == AccountKind.I_OWE }.id,
                interest = interest,
            ),
        )

    private fun dues(last: LocalDate) = store.snapshot().openDues(last).map { it.date to it.item.amount }

    private fun safe(): Long {
        val book = store.snapshot()
        return (book.ledger.safeToSpend(book.budget(today), today) as SafeToSpend.Enough).amount
    }

    private fun pay(id: Long, due: LocalDate): Change? {
        val item = store.plans().planned.first { it.id == id }
        val event = payingDraft(item, today).toEvent(store.accounts(), store.ledger())
        return store.confirmPlanned(id, due, today, event, item.name, today)
    }

    @Test
    fun aLoanTellsWhatIsPaidBackAndStartsOverOncePaidOff() {
        save(draft(EntryType.BORROW, "2000"))
        save(draft(EntryType.REPAY, "500"))
        val ben = people().single()

        val story = store.snapshot().loanStory(ben)
        assertEquals(2_000_00L to 500_00L, story.lent to story.paid)
        assertEquals(0.25f, story.part, 0.001f)
        // Money that came in is above zero and money that went out below, the latest first.
        assertEquals(listOf(-500_00L, 2_000_00L), story.last.map { it.money })

        save(draft(EntryType.REPAY, "1500"))
        save(draft(EntryType.BORROW, "300"))
        val next = store.snapshot().loanStory(ben)
        assertEquals(300_00L to 0L, next.lent to next.paid)
    }

    @Test
    fun aPersonIsAddedOnceToEachSideTheyAreOn() {
        save(draft(EntryType.BORROW, "500"))
        save(draft(EntryType.BORROW, "100", name = " ben "))
        assertEquals(listOf(AccountKind.I_OWE), people().map { it.kind })

        save(draft(EntryType.LEND, "200"))

        assertEquals(listOf(AccountKind.I_OWE, AccountKind.OWES_ME), people().map { it.kind })
        assertEquals(600_00L, left())
        assertEquals(200_00L, left(kind = AccountKind.OWES_ME))
    }

    @Test
    fun aPersonAndAnAccountCannotShareAName() {
        assertEquals(
            "An account already has that name. Give the person another one.",
            refusal(draft(EntryType.LEND, "100", name = "cash")),
        )
        assertEquals(emptyList<Any>(), people())

        save(draft(EntryType.LEND, "100"))

        val taken = assertThrows(IllegalArgumentException::class.java) {
            store.openAccount(AccountKind.BANK, "Ben", 0, forSpending = false, dueDay = null, today = today)
        }
        assertEquals("Someone on your loans has that name. Give the account another one.", taken.message)
    }

    @Test
    fun aRefusedLoanLeavesNobodyBehind() {
        assertThrows(IllegalArgumentException::class.java) { save(draft(EntryType.LEND, "0")) }

        assertEquals(emptyList<Any>(), people())
    }

    @Test
    fun borrowingLendingAndCollectingLeaveNetWorthAsItWas() {
        val before = netWorth()

        save(draft(EntryType.BORROW, "500"))
        save(draft(EntryType.LEND, "300", name = "Ana"))
        save(draft(EntryType.COLLECT, "100", name = "Ana"))

        assertEquals(before, netWorth())
        assertEquals(200_00L, left("Ana", AccountKind.OWES_ME))
        val loans = store.snapshot().loans(today)
        assertEquals(500_00L, loans.iOweTotal)
        assertEquals(200_00L, loans.owedToMeTotal)
    }

    @Test
    fun whatIsPaidOverTheLoanIsInterestAndUndoBringsTheLoanBack() {
        save(draft(EntryType.BORROW, "500"))
        val before = netWorth()

        val changes = save(draft(EntryType.REPAY, "600").copy(interest = "20"))

        val repaid = lastEvent() as Event.Repay
        assertEquals(500_00L, repaid.principal)
        assertEquals(100_00L, repaid.interest)
        assertEquals(before - 100_00, netWorth())
        assertEquals(0L, left())
        assertTrue(store.snapshot().loans(today).isEmpty)

        store.takeBack(changes, today)

        assertEquals(500_00L, left())
        assertEquals(before, netWorth())
    }

    @Test
    fun aRepaymentCanBeChanged() {
        save(draft(EntryType.BORROW, "500"))
        save(draft(EntryType.REPAY, "500"))

        // All of it was paid, and the entry being changed does not count against itself.
        val saved = store.snapshot().entries.last()
        save(saved.toDraft()!!.copy(amount = "300"))

        assertEquals(200_00L, left())
    }

    @Test
    fun aLoanFromBeforeIsNotMoneyMovingAndCanBeChanged() {
        val cash = Account(row("Cash").id, AccountKind.CASH)
        val before = netWorth()

        save(draft(EntryType.OWED_BY_ME, "1000"))
        save(draft(EntryType.OWED_TO_ME, "400", name = "Ana"))

        assertTrue(lastEvent() is Event.OpeningBalance)
        val book = store.snapshot()
        // It is on the person's page, not among what was done.
        assertTrue(book.done.none { it.transaction.event is Event.OpeningBalance })
        assertEquals(before - 600_00, netWorth())
        assertEquals(14_000_00L, store.ledger().balance(cash))

        val mine = store.snapshot().entries.first {
            (it.transaction.event as? Event.OpeningBalance)?.account?.kind == AccountKind.I_OWE
        }
        save(mine.toDraft()!!.copy(amount = "800"))

        assertEquals(800_00L, left())
    }

    @Test
    fun givingUpOnALoanIsAnExpenseAndClosesIt() {
        save(draft(EntryType.LEND, "300"))
        val before = netWorth()

        save(draft(EntryType.GIVE_UP, "300").copy(categoryId = row("Food").id))

        assertEquals(before - 300_00, netWorth())
        assertTrue(store.snapshot().loans(today).isEmpty)
    }

    @Test
    fun aRepaymentIsPlannedOnlyForSomethingOwed() {
        store.person(AccountKind.I_OWE, "Ben")

        val refused = assertThrows(IllegalArgumentException::class.java) { planRepayment(200_00, date(1, 10)) }

        assertEquals("Nothing is owed to them. Record the loan first.", refused.message)
    }

    @Test
    fun plannedRepaymentsAreTakenOffAndStopAtWhatIsLeft() {
        save(draft(EntryType.BORROW, "500"))
        val before = safe()

        planRepayment(200_00, date(1, 10))

        assertEquals("Repay Ben", store.plans().planned.single().name)
        assertEquals(before - 200_00, safe())
        assertEquals(
            listOf(date(1, 10) to 200_00L, date(2, 10) to 200_00L, date(3, 10) to 100_00L),
            dues(date(6, 30)),
        )
        assertEquals(listOf("Repay Ben"), store.snapshot().reminding(today).filter { !it.pay }.map { it.name }.distinct())
    }

    @Test
    fun payingAPlannedRepaymentOnceSkippingAndUndoing() {
        save(draft(EntryType.BORROW, "1000"))
        val id = planRepayment(200_00, date(1, 10), interest = 10_00)

        val first = pay(id, date(1, 10))

        assertNotNull(first)
        assertNull(pay(id, date(1, 10)))
        assertEquals(810_00L, left())
        store.skipPlanned(id, date(2, 10))
        assertEquals(listOf(date(3, 10) to 200_00L), dues(date(3, 31)))

        store.takeBack(listOf(first!!), today)

        assertEquals(1_000_00L, left())
        assertEquals(listOf(date(1, 10) to 200_00L, date(3, 10) to 200_00L), dues(date(3, 31)))
    }

    @Test
    fun nothingIsDueOnceTheLoanIsPaidOff() {
        save(draft(EntryType.BORROW, "500"))
        planRepayment(200_00, date(1, 10))

        save(draft(EntryType.REPAY, "500"))

        assertEquals(emptyList<Any>(), dues(date(6, 30)))
        assertEquals(emptyList<Any>(), store.snapshot().reminding(today).filter { !it.pay })
        // It stays in the list while the plan has dates, so that the plan can be changed or deleted.
        assertEquals(listOf(0L), store.snapshot().loans(today).iOwe.map { it.left })
    }

    @Test
    fun aTypedLoanIsSavedAndUndone() {
        val book = store.snapshot()
        val cards = readLog("lent Ben 500 Cash; borrowed 200 from Ana Cash", book.accounts, book.entries, today).cards

        val changes = cards.save(store, today)

        assertEquals(500_00L, left("Ben", AccountKind.OWES_ME))
        assertEquals(200_00L, left("Ana"))

        store.takeBack(changes, today)

        assertTrue(store.snapshot().loans(today).isEmpty)
        assertEquals(emptyList<Any>(), store.snapshot().knownPeople())
    }

    @Test
    fun aTypedPaymentToALenderConfirmsThePlannedRepayment() {
        save(draft(EntryType.BORROW, "500"))
        val id = planRepayment(200_00, date(1, 10))
        val book = store.snapshot()
        val typed = readLog("paid Ben 200 Cash", book.accounts, book.entries, today).cards.single()
        assertEquals(EntryType.REPAY, typed.draft.type)

        val offer = book.offers(typed.draft, today).single()
        assertEquals(Confirms.Bill(id, date(1, 10).toEpochDay()), offer.confirms)
        listOf(typed.copy(confirms = offer.confirms)).save(store, today)

        assertEquals(300_00L, left())
        assertEquals(listOf(date(2, 10) to 200_00L), dues(date(2, 28)))
    }
}
