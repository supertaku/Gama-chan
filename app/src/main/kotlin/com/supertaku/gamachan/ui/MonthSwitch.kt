package com.supertaku.gamachan.ui

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
        Arrow(90f, stringResource(R.string.month_previous), "month_previous", month > first) {
            onMonth(month.minusMonths(1))
        }
        Text(
            monthName(month),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).testTag("month_name").semantics { heading() },
        )
        Arrow(-90f, stringResource(R.string.month_next), "month_next", month < last) {
            onMonth(month.plusMonths(1))
        }
    }
}

@Composable
private fun Arrow(turn: Float, name: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(heard(Sound.MONTH, onClick), Modifier.size(48.dp).testTag(tag), enabled = enabled) {
        LiveIcon(
            LiveIcons.Chevron,
            { 1f },
            if (enabled) MaterialTheme.colorScheme.primary else LocalContentColor.current,
            Modifier.graphicsLayer { rotationZ = turn },
            description = name,
        )
    }
}
