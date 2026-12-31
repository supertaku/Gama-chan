package com.supertaku.gamachan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.history.weeksOf
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** A month on a card, a week to a line. [day] draws one date in the room it is given, and [foot] is under them. */
@Composable
fun MonthGrid(
    month: YearMonth,
    first: YearMonth,
    last: YearMonth,
    onMonth: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    foot: @Composable ColumnScope.() -> Unit = {},
    day: @Composable (LocalDate, Modifier) -> Unit,
) {
    // Little room at the sides, so that each day is wide enough to tap.
    FloatingCard(modifier, padding = PaddingValues(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 10.dp)) {
        MonthSwitch(month, first, last, onMonth)
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clearAndSetSemantics {}) {
            // From Sunday, as the weeks are.
            (0L until 7L).forEach {
                Text(
                    DayOfWeek.SUNDAY.plus(it).getDisplayName(TextStyle.NARROW, Locale.ENGLISH),
                    style = MaterialTheme.typography.labelMedium,
                    color = softer(),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        weeksOf(month).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    if (date == null) Spacer(Modifier.weight(1f)) else day(date, Modifier.weight(1f))
                }
            }
        }
        foot()
    }
}

/**
 * One day of a [MonthGrid]: its number, and [under] it whatever the calendar is about, drawn in the colour given.
 * [spoken] says all of it to a screen reader. A [faint] day has nothing to it yet. [fill] and [onFill] are for a
 * day that stands out by itself.
 */
@Composable
fun MonthDay(
    date: LocalDate,
    today: LocalDate,
    picked: Boolean,
    spoken: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    faint: Boolean = false,
    fill: Color? = null,
    onFill: Color? = null,
    /** Has room for an amount with dots under it, so that every week is as high as the next. */
    tall: Boolean = false,
    under: @Composable (ink: Color) -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val colors = MaterialTheme.colorScheme
    val ink = if (fill != null && onFill != null) onFill else if (picked) colors.onPrimaryContainer else colors.onSurface
    val background = fill ?: if (picked) colors.primaryContainer else colors.surfaceContainer
    // The day picked has a ring as well as a tint, and today a thin one.
    val ring = when {
        picked -> Modifier.border(2.dp, colors.primary, shape)
        date == today -> Modifier.border(1.dp, colors.outline, shape)
        else -> Modifier
    }

    Column(
        modifier
            .padding(1.dp)
            .heightIn(min = if (tall) 60.dp else 52.dp)
            .clip(shape)
            .background(background)
            .then(ring)
            .selectable(selected = picked, enabled = enabled, role = Role.Button, onClick = heard(Sound.CHOOSE, onClick))
            .testTag("day_${date.toEpochDay()}")
            .semantics(mergeDescendants = true) { contentDescription = spoken }
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            date.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (date == today || fill != null) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (faint) ink.copy(alpha = 0.38f) else ink,
            modifier = Modifier.clearAndSetSemantics {},
        )
        under(ink)
    }
}
