package com.supertaku.gamachan.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import java.time.YearMonth

/** The month being looked at, with a button to each side. A button with nowhere to go is greyed out. */
@Composable
fun MonthSwitch(month: YearMonth, first: YearMonth, last: YearMonth, onMonth: (YearMonth) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Arrow("‹", stringResource(R.string.month_previous), "month_previous", month > first) {
            onMonth(month.minusMonths(1))
        }
        Text(
            monthName(month),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).testTag("month_name").semantics { heading() },
        )
        Arrow("›", stringResource(R.string.month_next), "month_next", month < last) {
            onMonth(month.plusMonths(1))
        }
    }
}

@Composable
private fun Arrow(mark: String, name: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick,
        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag(tag).semantics { contentDescription = name },
        enabled = enabled,
    ) {
        // The name above says which way it goes, so the mark itself is not read.
        Text(mark, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.clearAndSetSemantics {})
    }
}
