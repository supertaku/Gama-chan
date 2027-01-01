package com.supertaku.gamachan.ui

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import com.supertaku.gamachan.R
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The day that is on screen, kept by the activity. None where a screen is open only for a moment, as in the widget. */
val LocalDay = compositionLocalOf<LocalDate?> { null }

/**
 * Today, for a screen. One that is left open is drawn again when the day changes, which it is not when it only asks the
 * clock. What was typed stays.
 */
@Composable
@ReadOnlyComposable
fun currentDay(): LocalDate = LocalDay.current ?: LocalDate.now()

/** What was typed as "coffee" is shown as "Coffee". */
fun String.capitalized(): String = replaceFirstChar { it.uppercaseChar() }

private val THIS_YEAR = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)
private val OTHER_YEAR = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH)

private val MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)

/** "Jan 2027". */
fun monthName(month: YearMonth): String = month.format(MONTH)

private val FULL_MONTH = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)

/** "January", for a month that is plainly the current one. */
fun fullMonth(month: YearMonth): String = month.format(FULL_MONTH)

private val SHORT_MONTH = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)

/** "Jan". */
fun shortMonth(month: YearMonth): String = month.format(SHORT_MONTH)

private val LONG_DAY = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH)

/** "Thursday, January 7", for today's own date. */
fun longDay(date: LocalDate): String = date.format(LONG_DAY)

private val SHORT = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val SHORT_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

private val LONG_DAY_YEAR = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.ENGLISH)

/** "Today", "Yesterday", "Tuesday, January 5", with the year when it is not this one. For a heading. */
fun headingDay(resources: Resources, date: LocalDate, today: LocalDate): String = when {
    date == today || date == today.minusDays(1) -> formatDay(resources, date, today)
    date.year == today.year -> longDay(date)
    else -> date.format(LONG_DAY_YEAR)
}

/** So far off that a date without its year would mislead. */
internal fun needsYear(date: LocalDate, today: LocalDate): Boolean =
    date > today.plusDays(300) || date < today.minusDays(300)

/** "Jan 8", with the year only when it is needed. */
fun shortDay(date: LocalDate, today: LocalDate): String =
    date.format(if (needsYear(date, today)) SHORT_YEAR else SHORT)

/** "Today", "Yesterday", "Wed, Dec 30", with the year when it is not this one. */
fun formatDay(resources: Resources, date: LocalDate, today: LocalDate): String = when (date) {
    today -> resources.getString(R.string.today)
    today.minusDays(1) -> resources.getString(R.string.yesterday)
    else -> date.format(if (date.year == today.year) THIS_YEAR else OTHER_YEAR)
}
