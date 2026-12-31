package com.supertaku.gamachan.setup

import androidx.annotation.StringRes
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.NameProblem
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.nameProblem
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import java.io.Serializable
import java.time.DayOfWeek

enum class PayChoice(@StringRes val label: Int) {
    MONTHLY(R.string.pay_monthly),
    WEEKLY(R.string.pay_weekly),
    IRREGULAR(R.string.pay_irregular),
}

/** One account as typed. [key] only tells the rows apart on screen. */
data class AccountDraft(
    val key: Int,
    val kind: AccountKind = AccountKind.CASH,
    val name: String = "",
    val balance: String = "",
    val forSpending: Boolean = true,
) : Serializable

/** Everything typed in first-run setup. Nothing is saved from it until the owner finishes. */
data class SetupDraft(
    val accounts: List<AccountDraft> = listOf(AccountDraft(key = 1)),
    val pay: PayChoice = PayChoice.MONTHLY,
    /** For pay on days of the month. 31 is the last day of any month. */
    val monthDays: Set<Int> = PaySchedule.DEFAULT.days,
    /** For weekly pay. */
    val weekday: DayOfWeek = DayOfWeek.FRIDAY,
    /** What a payday usually brings. Empty when it is not said. */
    val usualPay: String = "",
    /** The account pay goes into: its key while the accounts are only typed, and its id once they are saved. */
    val payInto: Long? = null,
) : Serializable {

    fun addAccount() = copy(accounts = accounts + AccountDraft(key = accounts.maxOf { it.key } + 1))

    fun change(account: AccountDraft) = copy(accounts = accounts.map { if (it.key == account.key) account else it })

    fun remove(account: AccountDraft) = copy(accounts = accounts.filter { it.key != account.key })

    /** The first thing to fix before setup can finish, or null. */
    @StringRes
    fun problem(): Int? {
        val names = nameProblem(accounts.map { it.name })
        return when {
            names == NameProblem.BLANK -> R.string.problem_name
            names == NameProblem.REPEATED -> R.string.problem_same_name
            accounts.any { parseCentavos(it.balance) == null } -> R.string.problem_amount
            payAccounts().isNotEmpty() && payAccount() == null -> R.string.problem_pay_account
            else -> payProblem()
        }
    }

    /** The typed accounts pay can go into. */
    fun payAccounts(): List<AccountDraft> = accounts.filter { it.kind.isMoney }

    /** The key of the one it goes into. With only one there is nothing to ask. */
    fun payAccount(): Int? = payAccounts().let { all -> all.singleOrNull() ?: all.find { it.key.toLong() == payInto } }?.key

    /** What to fix about the payday alone, or null. */
    @StringRes
    fun payProblem(): Int? = when {
        pay == PayChoice.MONTHLY && monthDays.isEmpty() -> R.string.problem_month_day
        parseCentavos(usualPay) == null -> R.string.problem_amount
        else -> null
    }

    // The next two need [problem] to be null.

    fun newAccounts() = accounts.map {
        NewAccount(
            name = it.name.trim(),
            kind = it.kind,
            balance = requireNotNull(parseCentavos(it.balance)),
            forSpending = it.forSpending && it.kind.isMoney,
            forPay = it.key == payAccount(),
        )
    }

    fun paySchedule(): PaySchedule = when (pay) {
        PayChoice.MONTHLY -> PaySchedule.Monthly(monthDays)
        PayChoice.WEEKLY -> PaySchedule.Weekly(weekday)
        // The dates are typed in later, as they become known.
        PayChoice.IRREGULAR -> PaySchedule.Irregular(emptySet())
    }
}

// The peso sign may come along with a pasted amount. Commas only where they separate thousands, so
// "12,50" is not read as 1,250.
private val AMOUNT = Regex("""(?:₱\s*)?(\d{1,3}(?:,\d{3})+|\d*)(?:\.(\d{0,2}))?""")

/** Centavos from what was typed, such as "1,250.50". Blank is zero. Null if it is not an amount. */
fun parseCentavos(text: String): Long? {
    val typed = text.trim()
    if (typed.isEmpty()) return 0
    val (grouped, cents) = AMOUNT.matchEntire(typed)?.destructured ?: return null
    val pesos = grouped.replace(",", "")
    if (pesos.length > 12 || pesos.isEmpty() && cents.isEmpty()) return null
    return pesos.ifEmpty { "0" }.toLong() * 100 + cents.padEnd(2, '0').toLong()
}
