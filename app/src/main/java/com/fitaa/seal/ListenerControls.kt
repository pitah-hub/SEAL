package com.fitaa.seal

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.fitaa.seal.sms.ListenerService

@Composable
fun ListenerControls() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(notificationsAllowed(context)) }
    var wanted by remember { mutableStateOf(AppPrefs.listenerEnabled(context)) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { allowed = it }

    Text("Notifications: ${if (allowed) "allowed" else "not allowed"}")
    if (!allowed) {
        Spacer(Modifier.height(8.dp))
        Button(onClick = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
            Text("Allow notifications")
        }
    }
    Spacer(Modifier.height(8.dp))
    Row {
        Button(onClick = {
            AppPrefs.setListenerEnabled(context, true)
            wanted = true
            ListenerService.start(context)
        }) { Text("Start listener") }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = {
            AppPrefs.setListenerEnabled(context, false)
            wanted = false
            ListenerService.stop(context)
        }) { Text("Stop") }
    }
    Text(
        if (wanted) "The listener restarts after a phone restart." else "Stopped on purpose. It stays off after a restart until you press Start.",
        style = MaterialTheme.typography.bodySmall
    )
}

private fun notificationsAllowed(context: Context): Boolean =
    Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
        context, Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED
