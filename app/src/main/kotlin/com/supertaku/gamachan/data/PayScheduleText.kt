package com.supertaku.gamachan.data

import com.supertaku.gamachan.engine.PaySchedule
import java.time.DayOfWeek
import java.time.LocalDate

/** How a pay schedule is kept in the settings: "monthly:15,31", "weekly:5" (Monday is 1) or "irregular:". */
object PayScheduleText {
    const val DEFAULT = "monthly:15,31"

    fun write(schedule: PaySchedule): String = when (schedule) {
        is PaySchedule.Monthly -> "monthly:" + schedule.days.sorted().joinToString(",")
        is PaySchedule.Weekly -> "weekly:" + schedule.day.value
        is PaySchedule.Irregular -> "irregular:" + schedule.dates.sorted().joinToString(",")
    }

    fun read(text: String): PaySchedule {
        val values = text.substringAfter(':').split(',').filter { it.isNotEmpty() }
        return when (text.substringBefore(':')) {
            "monthly" -> PaySchedule.Monthly(values.map { it.toInt() }.toSet())
            "weekly" -> PaySchedule.Weekly(DayOfWeek.of(values.single().toInt()))
            "irregular" -> PaySchedule.Irregular(values.map(LocalDate::parse).toSet())
            else -> error("Unknown pay schedule $text")
        }
    }
}
