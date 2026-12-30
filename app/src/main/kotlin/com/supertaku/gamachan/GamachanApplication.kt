package com.supertaku.gamachan

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.files.FilesController
import com.supertaku.gamachan.lock.AppLock
import com.supertaku.gamachan.receipt.ReceiptController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GamachanApplication : Application() {
    val store by lazy { Store(GamachanDatabase.open(this)) }

    /** For saves, which must finish even if the screen is rotated or closed. */
    val saving = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The widget was pressed, and the log bar has not been readied for it yet. */
    var quickAdd by mutableStateOf(false)

    /** Backup, restore and export. Kept here so that leaving for the file picker loses nothing. */
    val files by lazy { FilesController(this) }

    /** Reading a receipt. Kept here so that leaving for the camera loses nothing. */
    val receipts by lazy { ReceiptController(this) }

    /** Whether the app may show anything yet. It is forgotten with the process, which then starts locked. */
    val lock by lazy { AppLock(save = { on -> saving.launch { store.setAppLock(on) } }) }
}
