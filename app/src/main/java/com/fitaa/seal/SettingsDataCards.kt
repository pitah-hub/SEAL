package com.fitaa.seal

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.export.BackupRepository
import com.fitaa.seal.export.DecodeResult
import com.fitaa.seal.export.ExportKind
import com.fitaa.seal.export.ExportRange
import com.fitaa.seal.export.ExportText
import com.fitaa.seal.export.ExportWriter
import com.fitaa.seal.summary.SummaryNotifier
import com.fitaa.seal.summary.SummaryScheduler
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun SummaryCard() {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(AppPrefs.summaryEnabled(ctx)) }
    var message by remember { mutableStateOf<String?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) message = "Notifications are off, so the summary cannot show. Allow them in the phone's settings."
    }

    fun setOn(v: Boolean) {
        on = v
        message = null
        AppPrefs.setSummaryEnabled(ctx, v)
        SummaryScheduler.ensure(ctx)
        if (v && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    GlowCard(Modifier.fillMaxWidth(), glow = MaterialTheme.colorScheme.tertiary) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Daily summary at 8 PM", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(checked = on, onCheckedChange = { setOn(it) })
            }
            Text(
                "Customer money in, number of payments and the suggested set-aside. The phone may deliver it a few minutes late.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = {
                scope.launch {
                    message = try {
                        SummaryNotifier.post(ctx)
                    } catch (t: Throwable) {
                        "Could not send: ${t.message}"
                    }
                }
            }) { Text("Send a test now") }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        }
    }
}

@Composable
internal fun ExportCard(database: AppDatabase) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var range by remember { mutableStateOf(ExportRange.LAST_30) }
    var pending by remember { mutableStateOf<ExportKind?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun finish(uri: Uri?) {
        val kind = pending
        pending = null
        if (uri == null || kind == null) return
        busy = true
        scope.launch {
            message = try {
                ExportWriter.write(ctx, database, uri, kind, range)
            } catch (t: Throwable) {
                "Export failed: ${t.message}"
            }
            busy = false
        }
    }

    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { finish(it) }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { finish(it) }

    fun start(kind: ExportKind) {
        pending = kind
        message = null
        val name = ExportText.fileName(kind.slug, kind.ext, LocalDate.now())
        if (kind.ext == "csv") csv.launch(name) else pdf.launch(name)
    }

    GlowCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Export", style = MaterialTheme.typography.titleMedium)
            Text(
                "Ledger uses the range below. Cash flow always covers today, 7 days, 30 days and this month.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ExportRange.values().forEach { Pill(it.label, range == it, { range = it }, Modifier.weight(1f)) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy, modifier = Modifier.weight(1f), onClick = { start(ExportKind.LEDGER_CSV) }) { Text("Ledger CSV", maxLines = 1) }
                Button(enabled = !busy, modifier = Modifier.weight(1f), onClick = { start(ExportKind.LEDGER_PDF) }) { Text("Ledger PDF", maxLines = 1) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !busy, modifier = Modifier.weight(1f), onClick = { start(ExportKind.CASH_CSV) }) { Text("Cash flow CSV", maxLines = 1) }
                OutlinedButton(enabled = !busy, modifier = Modifier.weight(1f), onClick = { start(ExportKind.CASH_PDF) }) { Text("Cash flow PDF", maxLines = 1) }
            }
            if (busy) Text("Working...", style = MaterialTheme.typography.bodySmall)
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        }
    }
}

@Composable
internal fun BackupCard(database: AppDatabase) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<DecodeResult.Ok?>(null) }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                message = try {
                    BackupRepository.save(ctx, database, uri)
                } catch (t: Throwable) {
                    "Backup failed: ${t.message}"
                }
                busy = false
            }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                when (val r = BackupRepository.read(ctx, uri)) {
                    is DecodeResult.Error -> message = r.message
                    is DecodeResult.Ok -> pendingRestore = r
                }
                busy = false
            }
        }
    }

    GlowCard(Modifier.fillMaxWidth(), glow = MaterialTheme.colorScheme.secondary) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Backup and restore", style = MaterialTheme.typography.titleMedium)
            Text(
                "Saves what an inbox rescan cannot bring back: manual entries, tags, net worth, set-asides, rule log and taught rules. " +
                    "The file is not encrypted and does not hold your PIN.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy, modifier = Modifier.weight(1f), onClick = {
                    message = null
                    create.launch("seal-backup-${LocalDate.now()}.json")
                }) { Text("Save backup", maxLines = 1) }
                OutlinedButton(enabled = !busy, modifier = Modifier.weight(1f), onClick = {
                    message = null
                    open.launch(arrayOf("*/*"))
                }) { Text("Restore", maxLines = 1) }
            }
            if (busy) Text("Working...", style = MaterialTheme.typography.bodySmall)
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        }
    }

    pendingRestore?.let { r ->
        val made = if (r.data.createdAt > 0) {
            Instant.ofEpochMilli(r.data.createdAt).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        } else "an unknown date"
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Restore this backup?") },
            text = {
                Text(
                    "Made on $made with ${r.data.count()} items. Seal adds only what is missing. Nothing already here is " +
                        "changed or deleted, and your savings and reinvestment percentages are never lowered."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    busy = true
                    scope.launch {
                        message = try {
                            BackupRepository.restore(database, r.data, r.badRows).text()
                        } catch (t: Throwable) {
                            "Restore failed: ${t.message}"
                        }
                        pendingRestore = null
                        busy = false
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancel") } }
        )
    }
}
