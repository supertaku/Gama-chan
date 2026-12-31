package com.supertaku.gamachan.ui

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import com.supertaku.gamachan.data.Spot

/** The field the last save was refused for. [number] tells one refusal from the next, which goes there again. */
data class Problem(val spot: Spot, val number: Int)

/** The [Problem] of the form that is open. Null outside of one, and once something was changed. */
val LocalProblem = compositionLocalOf<Problem?> { null }

/** Whether the field at [spot] is what the last save was refused for. */
@Composable
internal fun troubled(spot: Spot?): Boolean = spot != null && LocalProblem.current?.spot == spot

/** The form moves here when a save is refused for this field. */
@Composable
internal fun Modifier.spot(spot: Spot?): Modifier {
    if (spot == null) return this
    val here = remember { BringIntoViewRequester() }
    val problem = LocalProblem.current?.takeIf { it.spot == spot }
    LaunchedEffect(problem) {
        if (problem == null) return@LaunchedEffect
        // The reason takes its room at the bottom first.
        repeat(2) { withFrameNanos {} }
        here.bringIntoView()
    }
    return bringIntoViewRequester(here)
}
