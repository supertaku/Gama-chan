package com.supertaku.gamachan.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.settings.ordinal
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.PillChip
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.heard
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** When pay is expected. */
@Composable
internal fun PayFields(draft: PayDraft, onChange: (PayDraft) -> Unit) {
    FloatingCard(padding = PaddingValues(20.dp), spacing = 10.dp) {
        CardHeading(stringResource(R.string.pay_title))
        Text(stringResource(R.string.pay_weekend_note))

        Column {
            PayChoice.entries.forEach { choice ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(
                            selected = draft.pay == choice,
                            role = Role.RadioButton,
                            onClick = heard(Sound.CHOOSE) { onChange(draft.copy(pay = choice)) },
                        )
                        .testTag("pay_${choice.name}"),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = draft.pay == choice, onClick = null)
                    Text(stringResource(choice.label))
                }
            }
        }

        when (draft.pay) {
            PayChoice.MONTHLY -> MonthDays(draft.monthDays) { onChange(draft.copy(monthDays = it)) }
            PayChoice.WEEKLY -> FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DayOfWeek.entries.forEach { day ->
                    PillChip(
                        day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                        selected = draft.weekday == day,
                        onClick = { onChange(draft.copy(weekday = day)) },
                        modifier = Modifier.testTag("weekday_${day.name}"),
                    )
                }
            }
            PayChoice.IRREGULAR -> Text(stringResource(R.string.pay_irregular_note))
        }
    }
}

/** The days of a month to tap, a week to a line. Its last working day has the room that is left, as 31. */
@Composable
private fun MonthDays(picked: Set<Int>, onChange: (Set<Int>) -> Unit) {
    fun tap(day: Int) = onChange(if (day in picked) picked - day else picked + day)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        (1 until LAST_DAY).chunked(DAYS_IN_LINE).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                line.forEach { day ->
                    DayToTap(day.toString(), ordinal(day), day in picked, { tap(day) }, Modifier.weight(1f).testTag("pay_day_$day"))
                }
                val room = DAYS_IN_LINE - line.size
                if (room > 0) {
                    val last = stringResource(R.string.pay_last_day)
                    DayToTap(
                        last,
                        last,
                        LAST_DAY in picked,
                        { tap(LAST_DAY) },
                        Modifier.weight(room.toFloat()).testTag("pay_day_$LAST_DAY"),
                    )
                }
            }
        }
    }
}

@Composable
private fun DayToTap(text: String, spoken: String, on: Boolean, onTap: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val tap = heard(Sound.CHOOSE, onTap)
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (on) colors.primaryContainer else colors.background)
            .then(if (on) Modifier.border(2.dp, colors.primary, shape) else Modifier)
            .toggleable(value = on, role = Role.Checkbox) { tap() }
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            Modifier.padding(horizontal = 4.dp).clearAndSetSemantics {},
            color = if (on) colors.onPrimaryContainer else colors.onSurface,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
    }
}

/** Stands for the last day of any month. */
private const val LAST_DAY = 31
private const val DAYS_IN_LINE = 7
