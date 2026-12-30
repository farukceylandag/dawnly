package app.dawnly.ui

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import app.dawnly.R

/** Asks for the phone's own lock, face or finger. A phone with none set has nothing to ask for. */
fun Activity.unlockThen(then: () -> Unit) {
    if (!getSystemService(KeyguardManager::class.java).isDeviceSecure) return then()
    BiometricPrompt
        .Builder(this)
        .setTitle(getString(R.string.hidden_apps))
        .setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        ).build()
        .authenticate(
            CancellationSignal(),
            mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    // The screen that asked may be gone by now.
                    if (!isDestroyed) then()
                }
            },
        )
}
