package com.fitaa.seal.security

import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner

tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

/** Fingerprint only (BIOMETRIC_STRONG). No face unlock: budget phones class it as weak. */
object BiometricHelper {
    private const val STRONG = BiometricManager.Authenticators.BIOMETRIC_STRONG
    private const val SETTLE_MS = 250L
    private const val GUARD_MS = 30_000L

    @Volatile
    private var showingSince = 0L

    fun available(ctx: Context): Boolean =
        BiometricManager.from(ctx).canAuthenticate(STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    /** Pressing "Use PIN" or backing out is not an error worth showing. Everything else is. */
    fun isReportable(code: Int): Boolean =
        code != BiometricPrompt.ERROR_NEGATIVE_BUTTON && code != BiometricPrompt.ERROR_USER_CANCELED

    private fun describe(code: Int, text: String): String =
        if (code == BiometricPrompt.ERROR_CANCELED) {
            "The fingerprint prompt was interrupted. Tap Use fingerprint to try again (code $code)."
        } else {
            "$text (code $code)"
        }

    fun prompt(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (code: Int, message: String) -> Unit
    ) {
        // One prompt at a time. A second request while one is showing would cancel the first.
        val now = SystemClock.elapsedRealtime()
        if (showingSince != 0L && now - showingSince < GUARD_MS) return
        showingSince = now

        fun show() {
            if (activity.isFinishing || activity.isDestroyed) {
                showingSince = 0L
                return
            }
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    showingSince = 0L
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    showingSince = 0L
                    onError(errorCode, describe(errorCode, errString.toString()))
                }
            }
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(STRONG)
                .setNegativeButtonText("Use PIN")
                .build()
            try {
                BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
            } catch (t: Throwable) {
                showingSince = 0L
                onError(-1, "Could not show the fingerprint prompt: ${t.message}")
            }
        }

        // A prompt shown before the window has focus can be cancelled silently, so wait until resumed.
        if (activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            activity.window.decorView.postDelayed({ show() }, SETTLE_MS)
        } else {
            activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onResume(owner: LifecycleOwner) {
                    owner.lifecycle.removeObserver(this)
                    activity.window.decorView.postDelayed({ show() }, SETTLE_MS)
                }
            })
        }
    }
}
