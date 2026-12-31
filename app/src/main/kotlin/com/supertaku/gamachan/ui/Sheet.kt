package com.supertaku.gamachan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.ui.theme.Silver

private val RiseEasing = CubicBezierEasing(0.2f, 0.95f, 0.25f, 1f)
internal val Shade = Color(0x8004140E)

/** True when a sheet takes the place of another, so that what is behind them stays dark in between. */
val LocalSheetBefore = staticCompositionLocalOf { false }

/**
 * A purse that slides up over the tabs, with something to check before it is saved. A tap above it or Back
 * closes it, and with [unsaved] asks first. [action] is what the button at its foot says, and [foot] are the
 * lesser things to do, `SideAction`s in a row under it.
 */
@Composable
fun Sheet(
    title: String,
    tag: String,
    message: String?,
    action: String,
    onClose: () -> Unit,
    onSave: () -> Unit,
    unsaved: Boolean,
    canSave: Boolean,
    foot: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    val close = { if (unsaved) asking = true else onClose() }
    BackHandler(onBack = close)
    if (asking) {
        DiscardDialog(
            onDiscard = {
                asking = false
                onClose()
            },
            onKeep = { asking = false },
        )
    }

    val motion = LocalMotion.current
    val before = LocalSheetBefore.current
    val shade = remember { Animatable(if (motion && !before) 0f else 1f) }
    val up = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(shade) { shade.animateTo(1f, tween(250)) }
    LaunchedEffect(up) { up.animateTo(1f, tween(420, easing = RiseEasing)) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val closing = stringResource(R.string.close)
        Spacer(
            Modifier
                .fillMaxSize()
                .drawBehind { drawRect(Shade, alpha = shade.value) }
                .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = heard(Sound.CLOSE, close))
                .semantics { contentDescription = closing }
                .testTag("close"),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = maxHeight * 0.92f)
                .graphicsLayer { translationY = (1f - up.value) * size.height }
                .rimmed(MaterialTheme.colorScheme.surfaceContainer, 32.dp, Silver, 8.dp, foot = 0.dp)
                // A tap on it does not reach what is behind.
                .pointerInput(Unit) {}
                .semantics { paneTitle = title }
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .windowInsetsPadding(WindowInsets.tappableElement.only(WindowInsetsSides.Bottom))
                .imePadding()
                .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 26.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .testTag(tag)
                        .padding(top = 22.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    content = content,
                )
                if (message != null) {
                    Text(
                        message,
                        Modifier.padding(bottom = 10.dp).testTag("message"),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                val touch = remember { MutableInteractionSource() }
                Button(
                    onSave,
                    Modifier.givesWay(touch).fillMaxWidth().heightIn(min = 56.dp).testTag("save"),
                    enabled = canSave,
                    interactionSource = touch,
                    sound = null,
                    colors = ButtonDefaults.buttonColors(
                        disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                        disabledContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) { Text(action, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
                if (foot != null) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        content = foot,
                    )
                }
            }
        }
    }
}
