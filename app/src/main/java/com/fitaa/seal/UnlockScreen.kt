package com.fitaa.seal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fitaa.seal.security.BiometricHelper
import com.fitaa.seal.security.PinStore
import com.fitaa.seal.security.VerifyResult
import com.fitaa.seal.security.findFragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One key of the PIN pad. */
@Composable
private fun PadKey(modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .aspectRatio(1.6f)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
fun UnlockScreen(onUnlocked: () -> Unit) {
    val activityCtx = LocalContext.current
    val ctx = activityCtx.applicationContext
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pinLength by produceState<Int?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { PinStore.pinLength(ctx) }
    }
    val fingerprintOn = remember { AppPrefs.fingerprintEnabled(ctx) && BiometricHelper.available(ctx) }

    fun submit() {
        if (busy || pin.length < 4) return
        busy = true
        val attempt = pin
        scope.launch {
            val result = withContext(Dispatchers.IO) { PinStore.verify(ctx, attempt) }
            busy = false
            when (result) {
                is VerifyResult.Ok -> onUnlocked()
                is VerifyResult.NoPin -> message = "No PIN is set."
                is VerifyResult.Wrong -> {
                    pin = ""
                    message = if (result.lockedForMs > 0)
                        "Wrong PIN. Locked for ${result.lockedForMs / 1000} seconds."
                    else "Wrong PIN (attempt ${result.failures})."
                }
                is VerifyResult.LockedOut -> {
                    pin = ""
                    message = "Too many attempts. Try again in ${result.msLeft / 1000 + 1} seconds."
                }
            }
        }
    }

    fun fingerprint() {
        val activity = activityCtx.findFragmentActivity() ?: return
        BiometricHelper.prompt(
            activity,
            title = "Unlock Seal",
            subtitle = "Use your fingerprint",
            onSuccess = { onUnlocked() },
            onError = { code, text -> if (BiometricHelper.isReportable(code)) message = text }
        )
    }

    // Ask once when the lock screen appears. The PIN pad stays usable the whole time.
    LaunchedEffect(Unit) { if (fingerprintOn) fingerprint() }

    fun press(d: Char) {
        if (busy || pin.length >= 6) return
        pin += d
        message = null
        if (pinLength != null && pin.length == pinLength) submit()
    }

    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(24.dp))
            SealLogo(Modifier.size(84.dp))
            Spacer(Modifier.height(12.dp))
            Text("Seal", style = MaterialTheme.typography.headlineLarge)
            Text("Enter your PIN", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val dots = maxOf(pinLength ?: 4, pin.length)
                repeat(dots) { i ->
                    val filled = i < pin.length
                    Box(
                        Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background)
                            .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                message ?: " ",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val rows = listOf("123", "456", "789")
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { d ->
                        PadKey(Modifier.weight(1f), onClick = { press(d) }) {
                            Text(d.toString(), style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // OK key: only needed when the PIN length is unknown (a PIN set before lengths were stored)
                PadKey(Modifier.weight(1f), enabled = pin.length >= 4 && !busy, onClick = { submit() }) {
                    Text("OK", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
                PadKey(Modifier.weight(1f), onClick = { press('0') }) {
                    Text("0", style = MaterialTheme.typography.headlineSmall)
                }
                PadKey(Modifier.weight(1f), onClick = { if (!busy && pin.isNotEmpty()) pin = pin.dropLast(1) }) {
                    BackspaceIcon(MaterialTheme.colorScheme.onSurface)
                }
            }
            if (fingerprintOn) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { fingerprint() }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FingerprintIcon(MaterialTheme.colorScheme.primary, Modifier.size(28.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Use fingerprint", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}
