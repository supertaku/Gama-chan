package com.supertaku.gamachan.lock

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal

/** The phone's own screen lock. A test stands in for it. */
interface PhoneLock {
    /** Whether the phone has a PIN, pattern or password. */
    fun isSet(context: Context): Boolean

    /**
     * Asks whoever holds the phone to prove it is theirs. Either [answer] is called with yes or no, on the
     * main thread, or [credential] is given a screen to start, whose result is the answer.
     */
    fun ask(activity: Activity, title: String, credential: (Intent) -> Unit, answer: (Boolean) -> Unit)
}

/** Android's fingerprint question, which offers the screen lock beside it. */
object AndroidPhoneLock : PhoneLock {
    override fun isSet(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java).isDeviceSecure

    override fun ask(activity: Activity, title: String, credential: (Intent) -> Unit, answer: (Boolean) -> Unit) {
        fun screenLockAlone() {
            val screen = activity.getSystemService(KeyguardManager::class.java)
                .createConfirmDeviceCredentialIntent(title, null)
            if (screen != null) credential(screen) else answer(false)
        }
        // Android 10 cannot be trusted to offer the screen lock in its question when no fingerprint is set.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            @Suppress("DEPRECATION")
            val fingerprint = activity.getSystemService(BiometricManager::class.java)?.canAuthenticate()
            if (fingerprint != BiometricManager.BIOMETRIC_SUCCESS) {
                screenLockAlone()
                return
            }
        }
        val question = BiometricPrompt.Builder(activity).setTitle(title)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            question.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
        } else {
            @Suppress("DEPRECATION")
            question.setDeviceCredentialAllowed(true)
        }
        val result = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = answer(true)

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                val cancelled = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                // Anything else is the fingerprint question failing, and must not shut the owner out.
                if (cancelled) answer(false) else screenLockAlone()
            }
        }
        question.build().authenticate(CancellationSignal(), activity.mainExecutor, result)
    }
}
