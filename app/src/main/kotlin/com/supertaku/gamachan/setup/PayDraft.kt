package com.supertaku.gamachan.setup

import androidx.annotation.StringRes
import com.supertaku.gamachan.R
import com.supertaku.gamachan.engine.PaySchedule
import java.io.Serializable
import java.time.DayOfWeek

enum class PayChoice(@StringRes val label: Int) {
    MONTHLY(R.string.pay_monthly),
    WEEKLY(R.string.pay_weekly),
    IRREGULAR(R.string.pay_irregular),
}

/** When pay comes, as typed. */
data class PayDraft(
    val pay: PayChoice = PayChoice.MONTHLY,
    /** For pay on days of the month. 31 is the last day of any month. */
    val monthDays: Set<Int> = PaySchedule.DEFAULT.days,
    /** For weekly pay. */
    val weekday: DayOfWeek = DayOfWeek.FRIDAY,
    /** What a payday usually brings. Empty when it is not said. */
    val usualPay: String = "",
    /** The account pay goes into. */
    val payInto: Long? = null,
) : Serializable {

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
