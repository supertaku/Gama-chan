package com.supertaku.gamachan.engine

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** When pay is expected. */
sealed interface PaySchedule {
    /**
     * The same days every month: one day for monthly pay, two for twice a month.
     * A day the month does not have means its last day, so 31 is always the end of the month.
     */
    data class Monthly(val days: Set<Int>) : PaySchedule {
        init {
            require(days.isNotEmpty() && days.all { it in 1..31 }) { "Pick days of the month from 1 to 31" }
        }

        internal fun datesIn(month: YearMonth) = days.map { month.atDay(minOf(it, month.lengthOfMonth())) }.distinct()
    }

    data class Weekly(val day: DayOfWeek) : PaySchedule

    /** Dates the owner types in. */
    data class Irregular(val dates: Set<LocalDate>) : PaySchedule

    companion object {
        /** The 15th and the last working day of the month. */
        val DEFAULT = Monthly(setOf(15, 31))
    }
}

/** [scheduled] is the schedule's own date and names this payday. [date] is when the money is expected. */
data class Payday(val scheduled: LocalDate, val date: LocalDate)

data class Paydays(
    val schedule: PaySchedule = PaySchedule.DEFAULT,
    /** Paydays the owner changed one at a time: scheduled date to new date. */
    val edits: Map<LocalDate, LocalDate> = emptyMap(),
    /** Confirmed paydays: scheduled date to the id of the transaction that recorded the money. */
    val received: Map<LocalDate, Long> = emptyMap(),
) {
    /**
     * The first payday after [today] that is not confirmed. Money has to last until then, so a payday
     * that is due today or late is passed over: its money does not count until it is confirmed.
     * Null if pay is irregular and no date is ahead.
     */
    fun next(ledger: Ledger, today: LocalDate): Payday? =
        possible(today)
            .map { Payday(it, dateOf(it)) }
            .filter { it.date > today && !ledger.recorded(received[it.scheduled], today) }
            .minByOrNull { it.date }

    /** When the money of the payday on [scheduled] is expected: after a weekend move or an edit. */
    fun dateOf(scheduled: LocalDate): LocalDate = edits[scheduled] ?: expected(scheduled)

    /**
     * Every payday expected from [from] to [to], both included, earliest first, confirmed or not. An
     * edited one is listed by its new date. This is how a payday that is late is found: [next] passes
     * over it.
     */
    fun between(from: LocalDate, to: LocalDate): List<Payday> {
        if (from > to) return emptyList()
        // A weekend moves a payday back up to two days, so one scheduled just past [to] can fall inside.
        val end = to.plusDays(2)
        val regular = when (schedule) {
            is PaySchedule.Irregular -> schedule.dates.toList()
            is PaySchedule.Monthly ->
                generateSequence(YearMonth.from(from)) { it.plusMonths(1) }
                    .takeWhile { it <= YearMonth.from(end) }
                    .flatMap { schedule.datesIn(it) }
                    .toList()
            is PaySchedule.Weekly ->
                generateSequence(from.with(TemporalAdjusters.nextOrSame(schedule.day))) { it.plusWeeks(1) }
                    .takeWhile { it <= end }
                    .toList()
        }
        val edited = edits.keys.filter { scheduled ->
            when (schedule) {
                is PaySchedule.Irregular -> scheduled in schedule.dates
                is PaySchedule.Monthly -> scheduled in schedule.datesIn(YearMonth.from(scheduled))
                is PaySchedule.Weekly -> scheduled.dayOfWeek == schedule.day
            }
        }
        return (regular + edited).distinct()
            .map { Payday(it, dateOf(it)) }
            .filter { it.date >= from && it.date <= to }
            .sortedBy { it.date.toEpochDay() }
    }

    // Scheduled weekends move to the Friday before. A date the owner typed stays as typed.
    private fun expected(scheduled: LocalDate): LocalDate = when {
        schedule is PaySchedule.Irregular -> scheduled
        scheduled.dayOfWeek == DayOfWeek.SATURDAY -> scheduled.minusDays(1)
        scheduled.dayOfWeek == DayOfWeek.SUNDAY -> scheduled.minusDays(2)
        else -> scheduled
    }

    // Every scheduled date that could be the next payday, including edited ones from any time.
    private fun possible(today: LocalDate): List<LocalDate> {
        // Far enough ahead to get past every confirmed payday.
        val end = today.plusMonths(received.size + 2L)
        return when (schedule) {
            is PaySchedule.Irregular -> schedule.dates.toList()
            is PaySchedule.Monthly ->
                generateSequence(YearMonth.from(today)) { it.plusMonths(1) }
                    .takeWhile { it <= YearMonth.from(end) }
                    .flatMap { schedule.datesIn(it) }
                    .toList() + edits.keys.filter { it in schedule.datesIn(YearMonth.from(it)) }
            is PaySchedule.Weekly ->
                generateSequence(today.with(TemporalAdjusters.nextOrSame(schedule.day))) { it.plusWeeks(1) }
                    .takeWhile { it <= end }
                    .toList() + edits.keys.filter { it.dayOfWeek == schedule.day }
        }
    }
}
