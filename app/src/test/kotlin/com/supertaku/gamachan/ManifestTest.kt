package com.supertaku.gamachan

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Looks at the manifest as built, with what the libraries add to it. A library can bring permissions without
 * anyone asking, and this app promises that everything stays on the phone.
 */
@RunWith(RobolectricTestRunner::class)
class ManifestTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun onlyTheAllowedPermissionsAreAskedFor() {
        val allowed = setOf(
            Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.RECEIVE_BOOT_COMPLETED,
            Manifest.permission.USE_BIOMETRIC,
            // Added by AndroidX for the app's own use. It gives no access to anything.
            "${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        )
        val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        val asked = info.requestedPermissions.orEmpty().toSet()
        assertEquals(emptySet<String>(), asked - allowed)
        // The list above is being read from the real manifest, not an empty one.
        assertEquals(true, Manifest.permission.USE_BIOMETRIC in asked)
    }

    /**
     * The installer opens the app in another way than its icon does. A second screen on top of the first would take
     * what the widget hands on, and it would be lost.
     */
    @Test
    fun theAppIsOneScreenHoweverItIsOpened() {
        val info = app.packageManager.getActivityInfo(ComponentName(app, MainActivity::class.java), 0)
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, info.launchMode)
    }

    @Test
    fun theLibrarysUsageReportsHaveNowhereToGo() {
        val runtime = "com.google.android.datatransport.runtime"
        for (name in listOf("backends.TransportBackendDiscovery", "scheduling.jobscheduling.JobInfoSchedulerService")) {
            assertThrows(name, PackageManager.NameNotFoundException::class.java) {
                app.packageManager.getServiceInfo(ComponentName(app.packageName, "$runtime.$name"), 0)
            }
        }
        val receiver = "$runtime.scheduling.jobscheduling.AlarmManagerSchedulerBroadcastReceiver"
        assertThrows(PackageManager.NameNotFoundException::class.java) {
            app.packageManager.getReceiverInfo(ComponentName(app.packageName, receiver), 0)
        }
    }
}
