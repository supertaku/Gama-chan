package com.supertaku.gamachan.lock

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supertaku.gamachan.R

/** How long the app can be away and still open without asking. Long enough for a glance at another app. */
const val LOCK_GRACE_MILLIS = 30_000L

enum class LockPurpose(@StringRes val title: Int) {
    UNLOCK(R.string.lock_ask_unlock),
    TURN_ON(R.string.lock_ask_on),
    TURN_OFF(R.string.lock_ask_off),
}

/**
 * Whether the app is open to whoever holds the phone. Whether the lock is wanted is a setting; this holds
 * only what has happened since the process started, so it starts locked.
 *
 * A phone without a screen lock opens the app even with the lock on. Whoever removed the screen lock had to
 * know it, and keeping the app shut would cut the owner off from records that are nowhere else.
 */
class AppLock(private val save: (on: Boolean) -> Unit) {
    var phone: PhoneLock = AndroidPhoneLock

    /** Counts milliseconds, sleep included. A test stands in for it. */
    var clock: () -> Long = SystemClock::elapsedRealtime

    var unlocked by mutableStateOf(false)
        private set

    /** Whether the phone had a screen lock when last looked at. */
    var phoneSecured by mutableStateOf(true)
        private set

    /** The question that is up, or null. */
    var asking by mutableStateOf<LockPurpose?>(null)
        private set

    private var question = 0
    private var leftAt: Long? = null

    fun locks(wanted: Boolean): Boolean = wanted && !unlocked && phoneSecured

    fun look(context: Context) {
        phoneSecured = phone.isSet(context)
    }

    /** The app is no longer on screen. */
    fun left() {
        if (unlocked && leftAt == null) leftAt = clock()
    }

    /** It is on screen again. */
    fun back() {
        val left = leftAt ?: return
        leftAt = null
        if (clock() - left >= LOCK_GRACE_MILLIS) unlocked = false
    }

    /** The lock is off. */
    fun open() {
        unlocked = true
    }

    /** For a lock left on by a phone that no longer has a screen lock, which has nothing to ask with. */
    fun turnOff() {
        if (!phoneSecured) save(false)
    }

    /**
     * Puts the phone's question up. A later question replaces an earlier one, whose answer is then ignored:
     * one that vanished without an answer must not leave the button dead.
     */
    fun ask(activity: Activity, purpose: LockPurpose, title: String, credential: (Intent) -> Unit) {
        val mine = ++question
        asking = purpose
        try {
            phone.ask(
                activity,
                title,
                credential = { if (mine == question) credential(it) },
                answer = { if (mine == question) answered(it) },
            )
        } catch (e: RuntimeException) {
            answered(false)
        }
    }

    /** The answer to the question that is up. */
    fun answered(passed: Boolean) {
        // A screen lock screen can outlive the process that asked for it. Passing it still opens the app.
        val purpose = asking ?: LockPurpose.UNLOCK
        asking = null
        if (!passed) return
        unlocked = true
        leftAt = null
        when (purpose) {
            LockPurpose.UNLOCK -> Unit
            LockPurpose.TURN_ON -> save(true)
            LockPurpose.TURN_OFF -> save(false)
        }
    }
}
