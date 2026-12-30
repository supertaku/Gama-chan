package com.supertaku.gamachan.lock

import android.view.WindowManager
import com.supertaku.gamachan.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class BlankPreviewTest {

    private fun secureWindow(): Boolean {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        return activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
    }

    @Test
    @Config(sdk = [29])
    fun onAndroid10TheWindowIsSecure() = assertEquals(true, secureWindow())

    @Test
    @Config(sdk = [32])
    fun onAndroid12TheWindowIsSecure() = assertEquals(true, secureWindow())

    // Only the picture among the recent apps is turned off, so screenshots still work.
    @Test
    @Config(sdk = [33])
    fun fromAndroid13ScreenshotsStillWork() = assertEquals(false, secureWindow())
}
