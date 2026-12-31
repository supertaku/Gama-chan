package com.supertaku.gamachan.settings

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo

/** An answer that comes sooner than this was not given by a person: the phone no longer asks. */
private const val NOT_ASKED_MILLIS = 400L

/** Whether the phone lets the app remind, and what [change] does about it: ask, or open the phone's own page. */
internal class ReminderSetting(val on: Boolean, val change: () -> Unit)

@Composable
internal fun rememberReminders(): ReminderSetting {
    val context = LocalContext.current
    // Looked at again on coming back from the question or from the phone's settings.
    val focused = LocalWindowInfo.current.isWindowFocused
    val on = remember(focused) {
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }
    var askedAt by remember { mutableLongStateOf(0L) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        // Refused before, the phone says no by itself. Its own page is then the only way.
        if (!allowed && SystemClock.elapsedRealtime() - askedAt < NOT_ASKED_MILLIS) {
            context.startActivity(notificationSettings(context))
        }
    }
    return ReminderSetting(on) {
        // Before Android 13 there is no question to ask.
        if (!on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askedAt = SystemClock.elapsedRealtime()
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            context.startActivity(notificationSettings(context))
        }
    }
}

/** The notifications of this app in the phone's own settings. */
private fun notificationSettings(context: Context) =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

/** The page of this app in the phone's own settings. */
internal fun appSettings(context: Context) = Intent(
    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
    Uri.fromParts("package", context.packageName, null),
)
