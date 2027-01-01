package com.supertaku.gamachan.accounts

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope.ResizeMode.Companion.scaleToBounds
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import com.supertaku.gamachan.ui.theme.LocalMotion

/**
 * Shows the accounts side by side or stacked. When that changes, each one glides from its old place to its new one and
 * grows or shrinks on the way, while its purse turns into its card. [order] has the id of the front card first: it
 * stays on top. The content puts `moves` on what it draws for an account.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun ChangingLayout(
    stacked: Boolean,
    order: List<Long>,
    content: @Composable (stacked: Boolean, moves: @Composable (Long) -> Modifier) -> Unit,
) {
    if (!LocalMotion.current) return content(stacked) { Modifier }
    SharedTransitionLayout(Modifier.fillMaxWidth()) {
        AnimatedContent(
            stacked,
            Modifier.fillMaxWidth(),
            transitionSpec = {
                fadeIn(tween(FADE)) togetherWith fadeOut(tween(FADE)) using
                    SizeTransform(clip = false) { _, _ -> spring(1f, Spring.StiffnessMediumLow) }
            },
            label = "accounts",
        ) { shown ->
            content(shown) { id ->
                Modifier.sharedBounds(
                    rememberSharedContentState(id),
                    this@AnimatedContent,
                    enter = fadeIn(tween(FADE)),
                    exit = fadeOut(tween(FADE)),
                    boundsTransform = Glide,
                    resizeMode = scaleToBounds(ContentScale.FillWidth, Alignment.TopStart),
                    zIndexInOverlay = (order.size - order.indexOf(id)).toFloat(),
                )
            }
        }
    }
}

private const val FADE = 260

@OptIn(ExperimentalSharedTransitionApi::class)
private val Glide = BoundsTransform { _, _ -> spring(0.84f, Spring.StiffnessMediumLow) }
