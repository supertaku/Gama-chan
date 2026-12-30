package com.supertaku.gamachan.receipt

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.GamachanApplication
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** What the text reader could tell anyone: nothing. */
@RunWith(RobolectricTestRunner::class)
class KeptToItselfTest {

    private val app: GamachanApplication = ApplicationProvider.getApplicationContext()
    private val kept = KeptToItself(app)
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) = Unit
        override fun onServiceDisconnected(name: ComponentName) = Unit
    }

    @Test
    fun theReaderCannotReachGooglePlayServices() {
        val report = Intent("com.google.android.gms.common.telemetry.service.START").setPackage("com.google.android.gms")

        assertFalse(kept.bindService(report, connection, Context.BIND_AUTO_CREATE))
        assertFalse(kept.bindService(report, Context.BIND_AUTO_CREATE, app.mainExecutor, connection))

        assertNull(shadowOf(app).nextStartedService)
        assertSame(kept, kept.applicationContext)
    }

    @Test
    fun theAppCannotUseTheInternet() {
        val asked = app.packageManager
            .getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toList()

        assertFalse(Manifest.permission.INTERNET in asked)
        assertFalse(Manifest.permission.ACCESS_NETWORK_STATE in asked)
    }
}
