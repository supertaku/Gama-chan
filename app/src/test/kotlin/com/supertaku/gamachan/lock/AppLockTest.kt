package com.supertaku.gamachan.lock

import androidx.activity.ComponentActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppLockTest {

    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).get()
    private val phone = FakePhoneLock()
    private val saved = mutableListOf<Boolean>()
    private var now = 0L
    private val lock = AppLock { saved += it }.also {
        it.phone = phone
        it.clock = { now }
    }

    private fun ask(purpose: LockPurpose) = lock.ask(activity, purpose, purpose.name) {}

    private fun unlock() {
        ask(LockPurpose.UNLOCK)
        phone.answer(true)
    }

    private fun awayFor(millis: Long) {
        lock.left()
        now += millis
        lock.back()
    }

    @Test
    fun aNewProcessIsLockedUntilTheAnswerIsYes() {
        assertTrue(lock.locks(true))
        assertFalse(lock.locks(false))

        ask(LockPurpose.UNLOCK)
        phone.answer(false)
        assertTrue(lock.locks(true))
        assertEquals(null, lock.asking)

        unlock()
        assertFalse(lock.locks(true))
        assertEquals(emptyList<Boolean>(), saved)
    }

    @Test
    fun itLocksAgainOnlyAfterTimeAway() {
        unlock()
        awayFor(LOCK_GRACE_MILLIS - 1)
        assertFalse(lock.locks(true))
        awayFor(LOCK_GRACE_MILLIS)
        assertTrue(lock.locks(true))
    }

    @Test
    fun theTimeAwayCountsFromTheFirstTimeItWasLeft() {
        unlock()
        lock.left()
        now += LOCK_GRACE_MILLIS
        lock.left()
        lock.back()
        assertTrue(lock.locks(true))
    }

    @Test
    fun anAnswerToAQuestionThatWasReplacedIsIgnored() {
        ask(LockPurpose.TURN_OFF)
        ask(LockPurpose.UNLOCK)
        phone.answers.first().invoke(true)
        assertTrue(lock.locks(true))
        assertEquals(LockPurpose.UNLOCK, lock.asking)
        assertEquals(emptyList<Boolean>(), saved)
    }

    @Test
    fun theSettingIsSavedOnlyAfterAYes() {
        ask(LockPurpose.TURN_ON)
        phone.answer(false)
        assertEquals(emptyList<Boolean>(), saved)
        ask(LockPurpose.TURN_ON)
        phone.answer(true)
        ask(LockPurpose.TURN_OFF)
        phone.answer(true)
        assertEquals(listOf(true, false), saved)
    }

    @Test
    fun aPhoneWithoutAScreenLockIsNotShut() {
        phone.set = false
        lock.look(activity)
        assertFalse(lock.locks(true))
        lock.turnOff()
        assertEquals(listOf(false), saved)

        phone.set = true
        lock.look(activity)
        assertTrue(lock.locks(true))
        lock.turnOff()
        assertEquals(listOf(false), saved)
    }

    @Test
    fun aQuestionThatCannotBeShownCountsAsNo() {
        phone.broken = true
        ask(LockPurpose.UNLOCK)
        assertTrue(lock.locks(true))
        assertEquals(null, lock.asking)
    }
}
