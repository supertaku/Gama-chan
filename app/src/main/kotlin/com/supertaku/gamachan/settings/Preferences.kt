package com.supertaku.gamachan.settings

import android.content.Context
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
    private var soundsNow by mutableStateOf(saved.getBoolean(SOUNDS, true))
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

    var sounds: Boolean
        get() = soundsNow
        set(next) {
            soundsNow = next
            saved.edit { putBoolean(SOUNDS, next) }
        }

    /** The guide has been seen or skipped, so it no longer opens by itself. */
    var guideSeen: Boolean
        get() = guideNow
        set(next) {
            guideNow = next
            saved.edit { putBoolean(GUIDE, next) }
        }

    private companion object {
        const val THEME = "theme"
        const val SHAKE = "shake"
        const val SOUNDS = "sounds"
        const val GUIDE = "guide_seen"
    }
}
