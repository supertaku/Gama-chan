package com.supertaku.gamachan.lock

import android.app.Activity
import android.os.Build
import android.view.WindowManager

/**
 * Keeps the records out of the picture of the app among the recent ones, lock or no lock. Android 13 has a
 * switch for just that. Before it, only marking the window as secure does, and that blocks screenshots and
 * screen recording of the app too.
 */
fun Activity.blankPreview() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        setRecentsScreenshotEnabled(false)
    } else {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}
