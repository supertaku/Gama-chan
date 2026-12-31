package com.supertaku.gamachan.mascot

import android.graphics.drawable.AnimatedImageDrawable
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow

/**
 * Android can say twice that a clip is over: when it ends, and when it is stopped at the same moment. It crashed
 * the app if nobody was listening any more by the second time.
 */
@RunWith(RobolectricTestRunner::class)
class ClipEndTest {

    private val clip = Shadow.newInstanceOf(AnimatedImageDrawable::class.java)
    private val scope = MainScope()

    private fun sayItEnded() = AnimatedImageDrawable::class.java.getDeclaredMethod("postOnAnimationEnd")
        .apply { isAccessible = true }.invoke(clip)

    @Test
    fun aClipThatEndsTwiceDoesNotStopTheApp() {
        var over = false
        scope.launch(Dispatchers.Main.immediate) {
            clip.awaitEnd()
            over = true
        }

        sayItEnded()
        sayItEnded()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(over)
    }

    @Test
    fun aClipLeftWhileItEndsDoesNotStopTheApp() {
        scope.launch(Dispatchers.Main.immediate) { clip.awaitEnd() }

        sayItEnded()
        scope.cancel()
        shadowOf(Looper.getMainLooper()).idle()
    }
}
