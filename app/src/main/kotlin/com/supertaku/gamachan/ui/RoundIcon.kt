package com.supertaku.gamachan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** An icon to tap by itself, with room for a thumb around it. [filled], it stands on a small round of its own. */
@Composable
internal fun RoundIcon(
    icon: LiveIcon,
    description: String,
    sound: Sound,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    /** For an arrow that points another way. */
    turned: Float = 0f,
) {
    val touch = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    IconButton(heard(sound, onClick), modifier.size(48.dp), interactionSource = touch) {
        Box(
            if (filled) Modifier.size(32.dp).background(colors.primaryContainer, CircleShape) else Modifier,
            contentAlignment = Alignment.Center,
        ) {
            LiveIcon(
                icon,
                playedByPress(touch),
                if (filled) colors.onPrimaryContainer else colors.onSurfaceVariant,
                if (turned == 0f) Modifier else Modifier.graphicsLayer { rotationZ = turned },
                description = description,
                size = if (filled) 20.dp else 24.dp,
            )
        }
    }
}

/** Leaves a page. An X, as "Close" is what is done to an account that is no longer used. */
@Composable
internal fun CloseButton(description: String, onClose: () -> Unit, modifier: Modifier = Modifier) =
    RoundIcon(LiveIcons.Cross, description, Sound.CLOSE, onClose, modifier)
