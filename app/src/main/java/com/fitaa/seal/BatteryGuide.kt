package com.fitaa.seal

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.fitaa.seal.health.GuideSpecs
import com.fitaa.seal.health.GuideStep
import com.fitaa.seal.health.IntentSpec

private fun IntentSpec.toIntent(): Intent {
    val i = Intent()
    action?.let { i.action = it }
    if (packageName != null && className != null) i.setClassName(packageName, className)
    dataUri?.let { i.data = Uri.parse(it) }
    extras.forEach { (k, v) -> i.putExtra(k, v) }
    return i
}

/** Tries each intent in turn. A phone without that screen throws, so we move on to the next. */
private fun openFirstThatWorks(ctx: Context, specs: List<IntentSpec>): Boolean {
    for (spec in specs) {
        try {
            ctx.startActivity(spec.toIntent())
            return true
        } catch (e: Exception) {
            // try the next one
        }
    }
    return false
}

private fun notificationsGranted(ctx: Context): Boolean =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

/** One-time card on the Dashboard until the owner taps "I have done these". */
@Composable
fun BatteryGuideBanner(onOpen: () -> Unit) {
    GlowCard(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp).clickable(onClick = onOpen),
        glow = MaterialTheme.colorScheme.secondary
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Keep Seal alive", style = MaterialTheme.typography.titleSmall)
                Text(
                    "4 quick phone settings so no payment is missed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onOpen) { Text("Open guide") }
        }
    }
}

@Composable
fun BatteryGuideDialog(onDone: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var message by remember { mutableStateOf<String?>(null) }
    var notifGranted by remember { mutableStateOf(notificationsGranted(ctx)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifGranted = it }
    val label = remember { ctx.applicationInfo.loadLabel(ctx.packageManager).toString() }

    fun open(step: GuideStep) {
        val ok = openFirstThatWorks(ctx, GuideSpecs.candidates(step, ctx.packageName, label))
        message = if (ok) null else "Could not open that screen. Open Settings, Apps, Seal instead."
    }

    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onDone) { Text("I have done these") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } },
        title = { Text("Keep Seal alive") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    "Some phones stop background apps to save battery. These settings stop that for Seal. " +
                        "Screens differ between phones, so Seal opens the closest page it can find.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                if (Build.VERSION.SDK_INT >= 33) {
                    GuideRow(
                        "Notifications",
                        "Lets Seal show a payment the moment it arrives.",
                        if (notifGranted) null else "Allow"
                    ) { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                }
                listOf(GuideStep.BATTERY, GuideStep.AUTOSTART, GuideStep.POPUP).forEach { step ->
                    GuideRow(step.title, step.help, "Open") { open(step) }
                }
                GuideRow(GuideStep.LOCK.title, GuideStep.LOCK.help, null) {}
                message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.error) }
            }
        }
    )
}

@Composable
private fun GuideRow(title: String, help: String, button: String?, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (button != null) Button(onClick = onClick, modifier = Modifier.padding(start = 8.dp)) { Text(button) }
    }
}
