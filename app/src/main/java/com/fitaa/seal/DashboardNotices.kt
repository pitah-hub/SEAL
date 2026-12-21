package com.fitaa.seal

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.health.ExitRecord
import com.fitaa.seal.health.HealthCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId

/** Reads Android's own record of why Seal's process ended. Needs Android 11 or newer. */
object HealthSource {
    fun exits(ctx: Context): List<ExitRecord> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return am.getHistoricalProcessExitReasons(ctx.packageName, 0, 20).map { ExitRecord(it.timestamp, it.reason) }
    }
}

/** Compact cards shown above the Dashboard: the health card and the one-time battery guide. */
@Composable
fun DashboardNotices(database: AppDatabase) {
    val ctx = LocalContext.current.applicationContext
    var guideDone by remember { mutableStateOf(AppPrefs.batteryGuideDone(ctx)) }
    var showGuide by remember { mutableStateOf(false) }

    Column {
        HealthBanner(database)
        if (!guideDone) BatteryGuideBanner { showGuide = true }
    }
    if (showGuide) {
        BatteryGuideDialog(
            onDone = {
                AppPrefs.setBatteryGuideDone(ctx, true)
                guideDone = true
                showGuide = false
            },
            onClose = { showGuide = false }
        )
    }
}

@Composable
fun HealthBanner(database: AppDatabase) {
    val ctx = LocalContext.current.applicationContext
    var exit by remember { mutableStateOf<ExitRecord?>(null) }
    LaunchedEffect(Unit) {
        exit = withContext(Dispatchers.IO) {
            HealthCheck.pending(HealthSource.exits(ctx), System.currentTimeMillis(), AppPrefs.healthShownAt(ctx))
        }
    }
    val e = exit ?: return
    val rows by remember(e) { database.healthDao().observeTillSince(e.timestamp) }.collectAsState(initial = emptyList())
    val text = HealthCheck.message(e, HealthCheck.recoveredCount(rows, e.timestamp), System.currentTimeMillis(), ZoneId.systemDefault())

    GlowCard(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
        glow = MaterialTheme.colorScheme.error
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = {
                AppPrefs.setHealthShownAt(ctx, e.timestamp)
                exit = null
            }) { Text("Dismiss") }
        }
    }
}
