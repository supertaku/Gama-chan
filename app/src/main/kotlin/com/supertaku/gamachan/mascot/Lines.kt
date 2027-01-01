package com.supertaku.gamachan.mascot

import android.content.res.Resources
import androidx.annotation.ArrayRes
import com.supertaku.gamachan.R
import com.supertaku.gamachan.home.LEARNING_DAYS
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.shortDay
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

/** What he says, and the clip that goes with it. */
data class Speech(val line: String, val clip: Clip?)

/**
 * Puts what he has to say into words, from res/values/mascot.xml. Where there are several ways to say the
 * same thing, [turn] picks one, so that the same turn always gives the same words.
 */
class Lines(
    private val resources: Resources,
    private val today: LocalDate,
    /** False when muted and in quiet mode. He then says only the useful part. */
    private val jokes: Boolean,
    private val turn: Int = today.toEpochDay().toInt(),
) {
    private fun say(@ArrayRes ways: Int, vararg values: Any): String {
        val all = resources.getStringArray(ways)
        return String.format(Locale.ENGLISH, all[turn.mod(all.size)], *values)
    }

    private fun weekday(date: LocalDate) = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

    /** The line on Home. */
    fun say(mood: Mood): Speech {
        val line = when (mood) {
            is Mood.PayExpected -> when {
                !mood.today -> say(R.array.gama_pay_late)
                jokes -> say(R.array.gama_pay_today)
                else -> say(R.array.gama_pay_today_plain)
            }
            Mood.Quiet -> say(R.array.gama_quiet)
            is Mood.GetReady -> say(R.array.gama_get_ready, shortDay(mood.payday, today))
            is Mood.Overdue ->
                if (mood.name == null) {
                    say(R.array.gama_overdue_many, mood.count)
                } else {
                    say(R.array.gama_overdue_one, mood.name)
                }
            is Mood.BillsSoon -> when (mood.until) {
                today -> say(R.array.gama_bills_today, mood.count)
                today.plusDays(1) -> say(R.array.gama_bills_tomorrow, mood.count)
                else -> say(R.array.gama_bills_until, mood.count, weekday(mood.until))
            }
            is Mood.Day -> listOfNotNull(opening(mood), spent(mood), next(mood.next)).joinToString(" ")
        }
        return Speech(line, mood.clip(jokes))
    }

    private fun opening(day: Mood.Day): String? = when (day.feel) {
        Feel.COMFORTABLE -> if (jokes && !day.serious) say(R.array.gama_comfortable) else null
        Feel.FAIR -> say(R.array.gama_fair)
        Feel.TIGHT -> say(R.array.gama_tight)
        Feel.UNKNOWN -> null
    }

    private fun spent(day: Mood.Day): String = when {
        day.spent == 0L -> say(R.array.gama_spent_none)
        day.little && day.feel != Feel.TIGHT -> say(R.array.gama_spent_little, formatPesos(day.spent))
        else -> say(R.array.gama_spent, formatPesos(day.spent))
    }

    private fun next(due: NextDue?): String? {
        if (due == null) return null
        return when (due.days) {
            0 -> say(R.array.gama_due_today, due.name)
            1 -> say(R.array.gama_due_tomorrow, due.name)
            else -> say(R.array.gama_due_day, due.name, weekday(due.date))
        }
    }

    /** What he answers to something just saved. */
    fun say(reaction: Reaction): Speech {
        val joking = jokes && reaction.mayJoke
        val line = when (reaction) {
            is Reaction.BigPurchase -> say(
                if (joking) R.array.gama_big_purchase else R.array.gama_big_purchase_plain,
                formatPesos(reaction.amount),
                reaction.category,
                formatPesos(reaction.perDay),
                shortDay(reaction.payday, today),
            )
            is Reaction.MoneyBack -> say(
                if (joking) R.array.gama_money_back else R.array.gama_money_back_plain,
                formatPesos(reaction.amount),
            )
            is Reaction.GoalReached -> say(
                if (joking) R.array.gama_goal_reached else R.array.gama_goal_reached_plain,
                reaction.name,
                formatPesos(reaction.saved),
            )
            is Reaction.Logged -> logged(reaction)
            Reaction.PayArrived -> say(if (joking) R.array.gama_pay_arrived else R.array.gama_pay_arrived_plain)
            is Reaction.BillPaid -> say(if (joking) R.array.gama_bill_paid else R.array.gama_bill_paid_plain, reaction.name)
            is Reaction.LoanDone -> say(R.array.gama_loan_done, reaction.person)
            Reaction.BackAfterGap -> say(R.array.gama_back_after_gap)
            Reaction.CoinsCounted -> say(R.array.gama_coins_counted)
        }
        // The coin that gets away belongs to the joke.
        val clip = if (reaction is Reaction.BigPurchase && !joking) Clip.ENTRY_LOGGED else reaction.clip
        return Speech(line, clip)
    }

    private fun logged(entry: Reaction.Logged): String {
        val left = entry.left
        return when {
            entry.count > 1 -> say(R.array.gama_logged_many, entry.count)
            entry.amount == null || entry.category == null -> say(R.array.gama_logged)
            left == null -> say(R.array.gama_logged_amount, formatPesos(entry.amount), entry.category)
            left < 0 -> say(R.array.gama_logged_over, formatPesos(abs(left)), entry.category)
            else -> say(R.array.gama_logged_left, formatPesos(left), entry.category)
        }
    }

    /** What he noticed in the records. */
    fun say(notice: Notice): String = when (notice) {
        is Notice.BudgetUsed -> when {
            notice.left < 0 -> say(R.array.gama_budget_over, notice.name, formatPesos(-notice.left))
            notice.daysLeft <= 0 -> say(R.array.gama_budget_last_day, notice.name, formatPesos(notice.left))
            else -> resources.getQuantityString(
                if (notice.level == HALF_GONE) R.plurals.gama_budget_half else R.plurals.gama_budget_low,
                notice.daysLeft, notice.name, notice.daysLeft, formatPesos(notice.left),
            )
        }
        is Notice.BudgetPace -> say(R.array.gama_budget_pace, notice.name, shortDay(notice.on, today))
        is Notice.Yesterday -> say(
            if (jokes && notice.treat) R.array.gama_yesterday else R.array.gama_yesterday_plain,
            notice.item,
            formatPesos(notice.amount),
        )
        is Notice.Habit -> {
            val turns = resources.getStringArray(R.array.gama_turns)
            val turn = turns.getOrNull(notice.times - FIRST_TURN)
            if (turn == null) {
                say(R.array.gama_habit_many, notice.item, notice.times, formatPesos(notice.total))
            } else {
                say(R.array.gama_habit, turn, notice.item, formatPesos(notice.total))
            }
        }
        is Notice.Weekday ->
            say(R.array.gama_weekday, notice.day.getDisplayName(TextStyle.FULL, Locale.ENGLISH), formatPesos(notice.usual))
        is Notice.NoSpending -> say(if (jokes) R.array.gama_no_spending else R.array.gama_no_spending_plain, notice.days)
        is Notice.GoalNear -> when (notice.paydays) {
            null -> say(R.array.gama_goal_near, notice.name, formatPesos(notice.left))
            else -> String.format(
                Locale.ENGLISH,
                resources.getStringArray(R.array.gama_goal_paydays).let { it[(notice.paydays - 1).coerceIn(it.indices)] },
                notice.name,
            )
        }
        is Notice.InRandom -> say(R.array.gama_in_random, formatPesos(notice.total), notice.most)
        is Notice.BillChanged -> say(
            if (notice.change > 0) R.array.gama_bill_more else R.array.gama_bill_less,
            notice.name,
            formatPesos(notice.amount),
            formatPesos(abs(notice.change)),
        )
        is Notice.LoanOpen -> say(if (notice.mine) R.array.gama_loan_mine else R.array.gama_loan_theirs, notice.name, formatPesos(notice.left))
    }

    /** After the last thing of the day. */
    fun end(): String = say(R.array.gama_all_for_today)

    private companion object {
        const val HALF_GONE = 50
        const val FIRST_TURN = 3
    }

    /** Poked too many times in a row. */
    fun dizzy(): Speech = Speech(say(if (jokes) R.array.gama_dizzy else R.array.gama_dizzy_plain), Clip.DIZZY)

    /** Held down. Without jokes he has nothing to say to that. */
    fun squeezed(): Speech? = if (jokes) Speech(say(R.array.gama_squeezed), Clip.SQUISH) else null

    /** Why he has the size [now], after a tap. He never says "Aray ko poo!" here. */
    fun why(reach: Reach, now: MascotSize): Speech {
        val wanted = reach.size
        val line = when (reach) {
            is Reach.Learning -> say(R.array.gama_size_learning, reach.day, LEARNING_DAYS)
            Reach.NoPayday -> say(R.array.gama_size_no_payday)
            is Reach.Short -> changing(wanted, now, reach.payday)
                ?: say(R.array.gama_size_short, shortDay(reach.payday, today))
            is Reach.Share -> changing(wanted, now, reach.payday) ?: say(
                when (wanted) {
                    MascotSize.ROUND -> R.array.gama_size_round
                    MascotSize.NORMAL -> R.array.gama_size_normal
                    else -> R.array.gama_size_slim
                },
                shortDay(reach.payday, today),
                reach.percent,
            )
        }
        return Speech(line, Clip.POKED)
    }

    // He is still on his way to the size the money calls for.
    private fun changing(wanted: MascotSize?, now: MascotSize, payday: LocalDate): String? = when {
        wanted == null || wanted == now -> null
        wanted > now -> say(R.array.gama_size_growing, shortDay(payday, today))
        else -> say(R.array.gama_size_shrinking, shortDay(payday, today))
    }
}
