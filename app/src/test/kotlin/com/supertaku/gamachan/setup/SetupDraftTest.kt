package com.supertaku.gamachan.setup

import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SetupDraftTest {

    private val cash = AccountDraft(key = 1, name = "Cash")
    private val ready = SetupDraft(accounts = listOf(cash))

    @Test
    fun readsAmountsAsCentavos() {
        val good = mapOf(
            "" to 0L,
            "0" to 0L,
            "250" to 250_00L,
            "1,250.50" to 1_250_50L,
            "1250.5" to 1_250_50L,
            ".05" to 5L,
            "20." to 20_00L,
            " 0.10 " to 10L,
            "₱250" to 250_00L,
            "₱ 1,250.50" to 1_250_50L,
            "999999999999.99" to 999_999_999_999_99L,
        )
        good.forEach { (typed, centavos) -> assertEquals(typed, centavos, parseCentavos(typed)) }

        listOf(".", "₱", "-5", "1.234", "12,50", "1,2500", "abc", "1.2.3", "1000000000000").forEach {
            assertNull(it, parseCentavos(it))
        }
    }

    @Test
    fun oneNamedAccountIsEnough() {
        assertNull(ready.problem())
        assertEquals(listOf(NewAccount("Cash", AccountKind.CASH, 0, forSpending = true, forPay = true)), ready.newAccounts())
        assertEquals(PaySchedule.DEFAULT, ready.paySchedule())
    }

    @Test
    fun saysWhatIsMissing() {
        assertEquals(R.string.problem_name, SetupDraft().problem())
        assertEquals(R.string.problem_amount, ready.change(cash.copy(balance = "lots")).problem())
        val twice = ready.addAccount().let { it.change(it.accounts.last().copy(name = " cash ")) }
        assertEquals(R.string.problem_same_name, twice.problem())
        val two = ready.addAccount().let { it.change(it.accounts.last().copy(name = "BDO", kind = AccountKind.BANK)) }
        assertEquals(R.string.problem_pay_account, two.problem())
        assertEquals(listOf(false, true), two.copy(payInto = 2).newAccounts().map { it.forPay })
        assertNull(two.copy(payInto = 2).problem())
        // The one that was picked is gone.
        val three = two.addAccount().let { it.change(it.accounts.last().copy(name = "Maya")) }.copy(payInto = 2)
        assertEquals(R.string.problem_pay_account, three.remove(three.accounts[1]).problem())
        assertEquals(R.string.problem_month_day, ready.copy(monthDays = emptySet()).problem())
    }

    @Test
    fun aCardIsNeverForSpending() {
        val card = ready.change(cash.copy(kind = AccountKind.CREDIT_CARD, balance = "100"))

        assertEquals(
            listOf(NewAccount("Cash", AccountKind.CREDIT_CARD, 100_00, forSpending = false)),
            card.newAccounts(),
        )
    }

    @Test
    fun makesEachPaySchedule() {
        assertEquals(PaySchedule.Monthly(setOf(5, 20)), ready.copy(monthDays = setOf(5, 20)).paySchedule())
        assertEquals(
            PaySchedule.Weekly(DayOfWeek.MONDAY),
            ready.copy(pay = PayChoice.WEEKLY, weekday = DayOfWeek.MONDAY).paySchedule(),
        )
        assertEquals(PaySchedule.Irregular(emptySet()), ready.copy(pay = PayChoice.IRREGULAR).paySchedule())
    }

    @Test
    fun addedRowsHaveTheirOwnKeys() {
        val three = ready.addAccount().addAccount()
        val again = three.remove(three.accounts[1]).addAccount()

        assertEquals(listOf(1, 3, 4), again.accounts.map { it.key })
    }
}
