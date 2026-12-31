package com.supertaku.gamachan.ui

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.Window
import com.supertaku.gamachan.settings.Preferences

/** A sound follows its touch at once. One that comes later than this has nothing to do with it. */
private const val TOUCH_MILLIS = 700L

/** Where across a screen this wide a touch is, from -1 at the left edge to 1 at the right. */
internal fun sideOf(x: Float, width: Int): Float = if (width <= 0) 0f else (2f * x / width - 1f).coerceIn(-1f, 1f)

/**
 * The sounds of a window, each leaning to where on the screen the button was touched. Every one is felt, and heard
 * unless the owner has turned off its kind.
 */
class ScreenSounds(
    private val window: Window,
    private val preferences: Preferences,
    private val player: () -> SoundPlayer,
) : Sounds {
    private var side = 0f
    private var touchedAt = Long.MIN_VALUE

    /** To be told of every touch, before what is touched is. */
    fun touched(event: MotionEvent) {
        side = sideOf(event.x, window.decorView.width)
        touchedAt = SystemClock.uptimeMillis()
    }

    override fun play(sound: Sound) {
        val view: View = window.decorView
        view.feel(sound.touch)
        if (!(if (sound.icon) preferences.iconSounds else preferences.buttonSounds)) return
        val just = touchedAt != Long.MIN_VALUE && SystemClock.uptimeMillis() - touchedAt < TOUCH_MILLIS
        player().play(sound, if (just && !sound.stays) side else sound.side)
    }
}
