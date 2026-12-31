package com.supertaku.gamachan

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.setAppLock
import com.supertaku.gamachan.files.FilesController
import com.supertaku.gamachan.lock.AppLock
import com.supertaku.gamachan.receipt.ReceiptController
import com.supertaku.gamachan.settings.Preferences
import com.supertaku.gamachan.setup.Setup
import com.supertaku.gamachan.ui.SoundPlayer
import com.supertaku.gamachan.widget.Asked
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

open class GamachanApplication : Application() {
    val store by lazy { Store(GamachanDatabase.open(this)) }

    /** How the app looks and sounds. */
    val preferences by lazy { Preferences(this) }

    /** The sounds of the icons, read in the background the first time they are asked for. */
    val sounds by lazy { SoundPlayer(this, saving) }

    /** For saves, which must finish even if the screen is rotated or closed. */
    val saving = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** What the widget's typing bar left for the app to open. It waits while the app is locked. */
    var asked by mutableStateOf<Asked?>(null)

    /** The setup that is open over the app, with the first account there already. */
    var setup by mutableStateOf<Setup?>(null)

    /** Backup, restore and export. Kept here so that leaving for the file picker loses nothing. */
    val files by lazy { FilesController(this) }

    /** Reading a receipt. Kept here so that leaving for the camera loses nothing. */
    val receipts by lazy { ReceiptController(this) }

    /** Whether the app may show anything yet. It is forgotten with the process, which then starts locked. */
    val lock by lazy { AppLock(save = { on -> saving.launch { store.setAppLock(on) } }) }
}
