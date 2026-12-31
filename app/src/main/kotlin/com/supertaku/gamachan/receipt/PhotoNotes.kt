package com.supertaku.gamachan.receipt

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.log.LogCard
import com.supertaku.gamachan.ui.FieldLabel
import com.supertaku.gamachan.ui.PillChip
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatDay
import com.supertaku.gamachan.ui.formatTypedPesos
import java.time.LocalDate

/**
 * What a card read from a photo says about itself, and the days to choose from when the date could be either of
 * two. Nothing is shown on any other card.
 */
@Composable
internal fun PhotoNotes(card: LogCard, accounts: List<AccountRow>, onDate: (Long) -> Unit) {
    val read = card.photo ?: return
    val today = currentDay()

    PhotoNote(stringResource(R.string.receipt_read_note), "photo_note")
    if (read.noDate && card.draft.date == today.toEpochDay()) {
        PhotoNote(stringResource(R.string.receipt_no_date), "photo_no_date")
    }
    // With a box of its own for the fee, the box says it.
    if (read.fee > 0 && !card.draft.takesFee(accounts)) {
        PhotoNote(stringResource(R.string.receipt_fee, formatTypedPesos(read.fee)), "photo_fee")
    }
    if (read.dates.size > 1) {
        val resources = LocalResources.current
        FieldLabel(stringResource(R.string.receipt_which_date))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            read.dates.forEachIndexed { index, day ->
                PillChip(
                    formatDay(resources, LocalDate.ofEpochDay(day), today),
                    selected = read.dateChosen && card.draft.date == day,
                    onClick = { onDate(day) },
                    modifier = Modifier.testTag("date_pick_$index"),
                )
            }
        }
    }
}

/** One line of explanation about a photo, on the card or on the empty form. */
@Composable
internal fun PhotoNote(text: String, tag: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.testTag(tag),
    )
}
