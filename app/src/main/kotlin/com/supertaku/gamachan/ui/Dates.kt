package com.supertaku.gamachan.ui

import android.content.res.Resources
import com.supertaku.gamachan.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val THIS_YEAR = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)
private val OTHER_YEAR = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH)

private val SHORT = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val SHORT_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

/** "Jan 8", with the year only when the date is so far off that it would mislead. */
fun shortDay(date: LocalDate, today: LocalDate): String =
    date.format(if (date > today.plusDays(300) || date < today.minusDays(300)) SHORT_YEAR else SHORT)

/** "Today", "Yesterday", "Wed, Dec 30", with the year when it is not this one. */
fun formatDay(resources: Resources, date: LocalDate, today: LocalDate): String = when (date) {
    today -> resources.getString(R.string.today)
    today.minusDays(1) -> resources.getString(R.string.yesterday)
    else -> date.format(if (date.year == today.year) THIS_YEAR else OTHER_YEAR)
}
