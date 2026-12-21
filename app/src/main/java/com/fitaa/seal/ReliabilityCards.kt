package com.fitaa.seal

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fitaa.seal.security.BiometricHelper
import com.fitaa.seal.security.findFragmentActivity

/** What the phone itself says about fingerprint, in words. */
private fun fingerprintStatus(ctx: Context): String =
    when (BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)) {
        BiometricManager.BIOMETRIC_SUCCESS -> "Ready: the phone has a fingerprint enrolled."
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
            "No fingerprint is enrolled. Add one in the phone's Settings, then come back."
        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> "The phone reports no fingerprint sensor that apps can use."
        BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "The fingerprint sensor is busy. Try again in a moment."
        BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> "A phone security update is needed before fingerprint works."
        else -> "Fingerprint is not available to apps on this phone."
    }

/** Fingerprint on/off. Turning it on needs a fingerprint scan first, so it cannot be enabled by mistake. */
@Composable
fun SecurityCard() {
    val activityCtx = LocalContext.current
    val ctx = activityCtx.applicationContext
    val scheme = MaterialTheme.colorScheme
    var enabled by remember { mutableStateOf(AppPrefs.fingerprintEnabled(ctx)) }
    var message by remember { mutableStateOf<String?>(null) }
    var testResult by remember { mutableStateOf<String?>(null) }
    val status = remember { fingerprintStatus(ctx) }
    val available = remember { BiometricHelper.available(ctx) }

    GlowCard(Modifier.fillMaxWidth(), glow = scheme.tertiary) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Fingerprint unlock", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = enabled,
                    onCheckedChange = { on ->
                        message = null
                        if (!on) {
                            AppPrefs.setFingerprintEnabled(ctx, false)
                            enabled = false
                        } else if (!available) {
                            message = status
                        } else {
                            val activity = activityCtx.findFragmentActivity()
                            if (activity == null) {
                                message = "Could not open the fingerprint prompt."
                            } else {
                                BiometricHelper.prompt(
                                    activity,
                                    title = "Turn on fingerprint unlock",
                                    subtitle = "Scan to confirm it works",
                                    onSuccess = {
                                        AppPrefs.setFingerprintEnabled(ctx, true)
                                        enabled = true
                                    },
                                    onError = { code, text -> if (BiometricHelper.isReportable(code)) message = text }
                                )
                            }
                        }
                    }
                )
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            Text("Your PIN always works as a fallback.", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            OutlinedButton(onClick = {
                testResult = null
                val activity = activityCtx.findFragmentActivity()
                if (activity == null) {
                    testResult = "Could not open the fingerprint prompt."
                } else {
                    BiometricHelper.prompt(
                        activity,
                        title = "Test fingerprint",
                        subtitle = "Scan to test",
                        onSuccess = { testResult = "Fingerprint worked." },
                        onError = { code, text ->
                            testResult = if (BiometricHelper.isReportable(code)) text else "Cancelled."
                        }
                    )
                }
            }) { Text("Test fingerprint now") }
            testResult?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.primary) }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.error) }
        }
    }
}

/** Reopens the battery guide after the one-time banner is gone. */
@Composable
fun KeepAliveCard() {
    val ctx = LocalContext.current.applicationContext
    var show by remember { mutableStateOf(false) }
    GlowCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Keep Seal alive", style = MaterialTheme.typography.titleMedium)
            Text(
                "Battery, Autostart and pop-up settings that stop the phone from putting Seal to sleep.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = { show = true }) { Text("Open the guide") }
        }
    }
    if (show) {
        BatteryGuideDialog(
            onDone = {
                AppPrefs.setBatteryGuideDone(ctx, true)
                show = false
            },
            onClose = { show = false }
        )
    }
}
