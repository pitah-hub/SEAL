package com.fitaa.seal

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Asks Android itself why Seal's process ended. Works with no Logcat and no USB,
 * so it can explain a death that happened while the phone was in your pocket.
 * Throwaway diagnostic: delete once the background question is settled.
 */
object ExitReasons {
    private val reasons = mapOf(
        0 to "UNKNOWN", 1 to "EXIT_SELF (app ended itself)", 2 to "SIGNALED (killed by a signal)",
        3 to "LOW_MEMORY (system reclaimed it)", 4 to "CRASH (Java exception)", 5 to "CRASH_NATIVE",
        6 to "ANR (app not responding)", 7 to "INITIALIZATION_FAILURE", 8 to "PERMISSION_CHANGE",
        9 to "EXCESSIVE_RESOURCE_USAGE", 10 to "USER_REQUESTED (force stop or swipe-away)",
        11 to "USER_STOPPED", 12 to "DEPENDENCY_DIED", 13 to "OTHER", 14 to "FREEZER",
        15 to "PACKAGE_STATE_CHANGE", 16 to "PACKAGE_UPDATED"
    )

    private val importance = mapOf(
        100 to "foreground", 125 to "foreground service", 150 to "top sleeping", 200 to "visible",
        230 to "perceptible", 300 to "service", 400 to "cached (background)", 1000 to "gone"
    )

    fun recent(context: Context, max: Int = 8): List<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return listOf("Needs Android 11 or newer")
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val fmt = SimpleDateFormat("MMM d HH:mm:ss", Locale.getDefault())
        val list = am.getHistoricalProcessExitReasons(context.packageName, 0, max).map { e ->
            val why = reasons[e.reason] ?: "reason ${e.reason}"
            val state = importance[e.importance] ?: "importance ${e.importance}"
            "${fmt.format(Date(e.timestamp))}  pid=${e.pid}\n  $why (code ${e.reason})\n  was: $state, status=${e.status}\n  ${e.description ?: ""}"
        }
        return list.ifEmpty { listOf("No recorded exits yet") }
    }
}

@Composable
fun ExitReasonsPanel() {
    val context = LocalContext.current.applicationContext
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    Button(onClick = { lines = ExitReasons.recent(context) }) { Text("Why did Seal die?") }
    lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
}
