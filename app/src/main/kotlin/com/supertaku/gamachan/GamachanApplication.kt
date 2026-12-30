package com.supertaku.gamachan

import android.app.Application
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class GamachanApplication : Application() {
    val store by lazy { Store(GamachanDatabase.open(this)) }

    /** For saves, which must finish even if the screen is rotated or closed. */
    val saving = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
