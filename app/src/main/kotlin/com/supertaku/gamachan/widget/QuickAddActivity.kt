package com.supertaku.gamachan.widget

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import com.supertaku.gamachan.GamachanApplication
import com.supertaku.gamachan.MainActivity

/**
 * What the widget opens. It shows nothing: it notes that the log bar is wanted and brings the app forward as
 * its icon would, so whatever was open there is kept and the app lock stands as ever.
 */
class QuickAddActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        (application as GamachanApplication).quickAdd = true
        startActivity(
            Intent.makeMainActivity(ComponentName(this, MainActivity::class.java))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        finish()
    }
}
