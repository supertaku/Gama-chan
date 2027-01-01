package com.supertaku.gamachan.settings

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.time.LocalDate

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
    private var stackedNow by mutableStateOf(saved.getBoolean(STACKED, false))
    private var cardOrderNow by mutableStateOf(
        saved.getString(CARD_ORDER, null).orEmpty().split(",").mapNotNull { it.toLongOrNull() },
    )
    private var shakeNow by mutableStateOf(saved.getBoolean(SHAKE, true))
    // There was one switch for both, which both start from.
    private var iconSoundsNow by mutableStateOf(saved.getBoolean(ICON_SOUNDS, saved.getBoolean(SOUNDS, true)))
    private var buttonSoundsNow by mutableStateOf(saved.getBoolean(BUTTON_SOUNDS, saved.getBoolean(SOUNDS, true)))
    private var toAskNow by mutableStateOf(
        saved.getString(TO_ASK, null).orEmpty().split(",").mapNotNull { it.toLongOrNull() }.toSet(),
    )

    var theme: Theme
        get() = themeNow
        set(next) {
            themeNow = next
            saved.edit { putString(THEME, next.name) }
        }

    /** The accounts are shown as bank cards on each other, and not as purses side by side. */
    var stackedCards: Boolean
        get() = stackedNow
        set(next) {
            stackedNow = next
            saved.edit { putBoolean(STACKED, next) }
        }

    /** The stacked cards by the id of their account, the front one first. */
    var cardOrder: List<Long>
        get() = cardOrderNow
        set(next) {
            cardOrderNow = next
            saved.edit { putString(CARD_ORDER, next.joinToString(",")) }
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

    /** The step of how to set up the app that was opened last, from 0. */
    var guideStep: Int
        get() = saved.getInt(GUIDE_STEP, 0)
        set(next) = saved.edit { putInt(GUIDE_STEP, next) }

    /**
     * The day, since 1970-01-01, on which Gama-chan last said each thing he noticed, by its key. Of no use on another
     * phone, like [toAsk].
     */
    fun noticed(): Map<String, Long> = saved.getString(NOTICED, null).orEmpty().lines().mapNotNull { line ->
        line.substringAfterLast(' ', "").toLongOrNull()?.let { line.substringBeforeLast(' ') to it }
    }.toMap()

    /** What is long past is forgotten, a while after any budget it was about. */
    fun notice(key: String, today: LocalDate) {
        val now = today.toEpochDay()
        val next = noticed().filterValues { it > now - NOTICED_DAYS } + (key.replace('\n', ' ') to now)
        saved.edit { putString(NOTICED, next.entries.joinToString("\n") { "${it.key} ${it.value}" }) }
    }

    private companion object {
        const val NOTICED = "noticed"
        const val NOTICED_DAYS = 400L

        const val THEME = "theme"
        const val SHAKE = "shake"
        const val STACKED = "stacked_cards"
        const val CARD_ORDER = "card_order"
        const val SOUNDS = "sounds"
        const val ICON_SOUNDS = "icon_sounds"
        const val BUTTON_SOUNDS = "button_sounds"
        const val TO_ASK = "to_ask"
        const val GUIDE_STEP = "guide_step"
    }
}

/** What the owner chose, or what the phone is set to. */
@Composable
fun Preferences.isDark(): Boolean = when (theme) {
    Theme.PHONE -> isSystemInDarkTheme()
    Theme.LIGHT -> false
    Theme.DARK -> true
}
