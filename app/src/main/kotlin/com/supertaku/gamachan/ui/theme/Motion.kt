package com.supertaku.gamachan.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo

/** False when animations are turned off on the phone: everything then shows its final state at once. */
val LocalMotion = staticCompositionLocalOf { true }

/** Comes to rest gently: cards rising, bars growing. */
val SettleEasing: Easing = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f)

/** Slides a little past its place: the highlight of the tabs and of a section switch. */
val SlideEasing: Easing = CubicBezierEasing(0.3f, 1.25f, 0.5f, 1f)

/** Pops up a little too large: chips and the "Saved" line. */
val PopEasing: Easing = CubicBezierEasing(0.3f, 1.5f, 0.5f, 1f)

/** Swings well past and back: the tab bar let go of. */
val SpringEasing: Easing = CubicBezierEasing(0.2f, 1.9f, 0.35f, 1f)

@Composable
internal fun motionIsOn(): Boolean {
    val resolver = LocalContext.current.contentResolver
    // Looked at again on coming back from the phone's settings.
    val focused = LocalWindowInfo.current.isWindowFocused
    return remember(resolver, focused) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
}
