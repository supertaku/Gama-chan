package com.supertaku.gamachan.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The full-width button under a list, which adds to it. */
@Composable
internal fun WideButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val touch = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick,
        modifier.givesWay(touch).fillMaxWidth().heightIn(min = 54.dp),
        interactionSource = touch,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 17.sp))
    }
}
