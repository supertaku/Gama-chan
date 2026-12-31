package com.supertaku.gamachan

/**
 * The app as most tests need it: with the guide already seen.
 * Robolectric finds it by its name.
 */
class TestGamachanApplication : GamachanApplication() {
    override fun onCreate() {
        super.onCreate()
        preferences.guideSeen = true
    }
}
