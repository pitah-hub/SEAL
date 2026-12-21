package com.fitaa.seal

import android.Manifest
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.fitaa.seal.data.DatabaseProvider
import com.fitaa.seal.sms.InboxScanner
import com.fitaa.seal.sms.ScanSummary
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

// The automatic scan runs once per app process, not on every recomposition.
internal object ScanState {
    @Volatile var autoRan = false
}

@Composable
fun ScanControls(autoRun: Boolean = false) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var running by remember { mutableStateOf(false) }
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted = it }

    val isDebug = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    fun startScan(full: Boolean = false) {
        if (running) return
        running = true
        scope.launch {
            lines = try {
                val db = DatabaseProvider.get(appContext)
                describe(InboxScanner.scan(appContext, db, isDebug, full))
            } catch (t: Throwable) {
                listOf("Scan FAILED: ${t::class.java.simpleName}: ${t.message}")
            }
            running = false
        }
    }

    LaunchedEffect(granted) {
        if (autoRun && granted && !ScanState.autoRan) {
            ScanState.autoRan = true
            startScan()
        }
    }

    Text("READ_SMS: ${if (granted) "granted" else "not granted"}")
    Spacer(Modifier.height(8.dp))
    if (!granted) {
        Button(onClick = { launcher.launch(Manifest.permission.READ_SMS) }) { Text("Allow inbox access") }
    } else {
        Button(enabled = !running, onClick = { startScan() }) {
            Text(if (running) "Scanning..." else "Scan inbox")
        }
        TextButton(enabled = !running, onClick = { startScan(full = true) }) { Text("Full rescan (whole inbox)") }
    }
    lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
}

private fun describe(s: ScanSummary): List<String> = listOf(
    "Scan finished: ${s.read} messages read since " + (
        if (s.sinceMillis == 0L) "the beginning"
        else Instant.ofEpochMilli(s.sinceMillis).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    ) + ", ${s.fromMpesa} from M-Pesa",
    "saved ${s.saved}, duplicates ${s.duplicates}, log-only ${s.loggedOnly}",
    "quarantined ${s.quarantined}, already quarantined ${s.alreadyQuarantined}",
    "waiting for a profile ${s.waitingForProfile}, failed ${s.failed}",
    if (s.ignoredButLooksLikeMpesa == 0) "No ignored texts look like M-Pesa"
    else "WARNING: ${s.ignoredButLooksLikeMpesa} ignored texts look like M-Pesa. Senders: ${s.suspectSenders.joinToString()}"
)

/**
 * Invisible: runs the inbox scan once per app process when SMS access is already granted
 * and the "scan when Seal opens" setting is on. The shell composes it, so the scan happens
 * on open whichever tab you land on.
 */
@Composable
fun AutoScan() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val isDebug = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED
        if (granted && AppPrefs.autoScanOnOpen(appContext) && !ScanState.autoRan) {
            ScanState.autoRan = true
            try {
                InboxScanner.scan(appContext, DatabaseProvider.get(appContext), isDebug)
            } catch (_: Throwable) {
                // the next manual scan will show the error
            }
        }
    }
}
