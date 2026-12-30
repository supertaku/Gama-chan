package com.supertaku.gamachan.receipt

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import java.util.concurrent.Executor

/**
 * The app as the text reader gets to see it: everything but other apps.
 *
 * Google's library tells Google Play services, which has internet access of its own, that a text was read and
 * how long it took. It does so by binding to a service there, and this is where that is refused. Reading needs
 * no other app, as the model is inside this one, and the library carries on without an answer.
 */
internal class KeptToItself(app: Context) : ContextWrapper(app) {
    // The library asks for this one and keeps it.
    override fun getApplicationContext(): Context = this

    override fun bindService(service: Intent, conn: ServiceConnection, flags: Int): Boolean =
        isOwn(service) && super.bindService(service, conn, flags)

    override fun bindService(service: Intent, flags: Int, executor: Executor, conn: ServiceConnection): Boolean =
        isOwn(service) && super.bindService(service, flags, executor, conn)

    private fun isOwn(service: Intent): Boolean = (service.component?.packageName ?: service.`package`) == packageName
}
