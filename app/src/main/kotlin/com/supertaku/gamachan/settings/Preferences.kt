package com.supertaku.gamachan.settings

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** Light, dark, or whichever the phone is set to. */
enum class Theme { PHONE, LIGHT, DARK }

/**
 * How the app looks and sounds on this phone. Kept apart from the records: a backup does not carry these, and
 * they are there before the database has been read.
 */
class Preferences(context: Context) {
    private val saved = context.getSharedPreferences("look", Context.MODE_PRIVATE)

    private var themeNow by mutableStateOf(
        Theme.entries.find { it.name == saved.getString(THEME, null) } ?: Theme.PHONE,
    )
    private var shakeNow by mutableStateOf(saved.getBoolean(SHAKE, true))
    // There was one switch for both, which both start from.
    private var iconSoundsNow by mutableStateOf(saved.getBoolean(ICON_SOUNDS, saved.getBoolean(SOUNDS, true)))
    private var buttonSoundsNow by mutableStateOf(saved.getBoolean(BUTTON_SOUNDS, saved.getBoolean(SOUNDS, true)))
    private var toAskNow by mutableStateOf(
        saved.getString(TO_ASK, null).orEmpty().split(",").mapNotNull { it.toLongOrNull() }.toSet(),
    )
    private var guideNow by mutableStateOf(saved.getBoolean(GUIDE, false))

    var theme: Theme
        get() = themeNow
        set(next) {
            themeNow = next
            saved.edit { putString(THEME, next.name) }
        }

    /** Shaking the phone switches between light and dark. */
    var shake: Boolean
        get() = shakeNow
        set(next) {
            shakeNow = next
            saved.edit { putBoolean(SHAKE, next) }
        }

    /** Tabs, the + and whatever else is an icon can be heard. */
    var iconSounds: Boolean
        get() = iconSoundsNow
        set(next) {
            iconSoundsNow = next
            saved.edit { putBoolean(ICON_SOUNDS, next) }
        }

    /** So can choices, switches and all other buttons, and what is saved with them. */
    var buttonSounds: Boolean
        get() = buttonSoundsNow
        set(next) {
            buttonSoundsNow = next
            saved.edit { putBoolean(BUTTON_SOUNDS, next) }
        }

    val anySounds: Boolean get() = iconSounds || buttonSounds

    /** The guide has been seen or skipped, so it no longer opens by itself. */
    var guideSeen: Boolean
        get() = guideNow
        set(next) {
            guideNow = next
            saved.edit { putBoolean(GUIDE, next) }
        }

    /**
     * Entries saved from the widget while the app was locked, by id. Home asks which bill they paid, if any. They
     * are of no use on another phone, so a backup does not carry them either.
     */
    var toAsk: Set<Long>
        get() = toAskNow
        set(next) {
            toAskNow = next
            saved.edit { putString(TO_ASK, next.joinToString(",")) }
        }

    private companion object {
        const val THEME = "theme"
        const val SHAKE = "shake"
        const val SOUNDS = "sounds"
        const val ICON_SOUNDS = "icon_sounds"
        const val BUTTON_SOUNDS = "button_sounds"
        const val GUIDE = "guide_seen"
        const val TO_ASK = "to_ask"
    }
}

/** What the owner chose, or what the phone is set to. */
@Composable
fun Preferences.isDark(): Boolean = when (theme) {
    Theme.PHONE -> isSystemInDarkTheme()
    Theme.LIGHT -> false
    Theme.DARK -> true
}
