package com.xnotes.platform

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal

/** Efnotes: a fingerprint in the passcode's place, through the system's own sheet. Android 10 and on, where the system says whether there is one. */
internal object Fingerprint {

    /** Whether the device has a reader and someone's finger on record. */
    fun ready(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val m = context.getSystemService(BiometricManager::class.java) ?: return false
        val said = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) m.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        else @Suppress("DEPRECATION") m.canAuthenticate()
        said == BiometricManager.BIOMETRIC_SUCCESS
    }.getOrDefault(false)

    /** Puts the system's sheet up under [title], [cancel] on its one button; [onPass] when the finger is known. What is returned takes the sheet down. */
    fun ask(context: Context, title: String, cancel: String, onPass: () -> Unit): CancellationSignal? = runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val signal = CancellationSignal()
        BiometricPrompt.Builder(context)
            .setTitle(title)
            .setNegativeButton(cancel, context.mainExecutor) { _, _ -> }
            .setConfirmationRequired(false)
            .build()
            .authenticate(signal, context.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onPass()
            })
        signal
    }.getOrNull()
}
