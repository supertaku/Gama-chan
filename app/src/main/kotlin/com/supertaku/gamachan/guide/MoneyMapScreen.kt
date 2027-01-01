package com.supertaku.gamachan.guide

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.FormScreen

/** The way of the owner's money through the app, as a picture, with what each part means below it. */
@Composable
fun MoneyMapScreen(onClose: () -> Unit) {
    FormScreen(
        title = stringResource(R.string.map_title),
        tag = "screen_MoneyMap",
        message = null,
        onClose = onClose,
        onSave = null,
        carded = false,
    ) {
        MoneyMap()
        FloatingCard(spacing = 16.dp) {
            CardHeading(stringResource(R.string.map_meaning))
            Meaning(1, R.string.map_pay, R.string.map_said_1)
            Meaning(2, R.string.map_accounts, R.string.map_said_2)
            Meaning(3, R.string.map_first, R.string.map_said_3)
            Meaning(4, R.string.safe_to_spend, R.string.map_said_4)
            Meaning(5, R.string.map_entries, R.string.map_said_5)
            Meaning(6, R.string.map_next, R.string.map_said_6)
            Meaning(null, R.string.map_outside, R.string.map_outside_note)
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun Meaning(number: Int?, @StringRes name: Int, @StringRes said: Int) {
    Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp)) {
        if (number != null) NumberDot(number, strong = false) else Spacer(Modifier.size(28.dp))
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(name), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(said), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
