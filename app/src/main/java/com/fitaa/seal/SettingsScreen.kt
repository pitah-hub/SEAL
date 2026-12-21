package com.fitaa.seal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.data.DatabaseProvider
import com.fitaa.seal.data.Profile
import com.fitaa.seal.data.ProfileType
import com.fitaa.seal.security.PinStore
import com.fitaa.seal.security.VerifyResult
import com.fitaa.seal.settings.PinChange
import com.fitaa.seal.settings.ProfileEdit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val db by produceState<AppDatabase?>(initialValue = null) { value = DatabaseProvider.get(ctx) }
    val database = db

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "set-back") { TextButton(onClick = onBack) { Text("Back") } }
        item(key = "set-header") { ScreenHeader("Settings") }
        item(key = "set-security") { SecurityCard() }
        item(key = "set-pin") { ChangePinCard() }
        if (database != null) {
            item(key = "set-profiles") { ProfilesCard(database) }
            item(key = "set-summary") { SummaryCard() }
            item(key = "set-export") { ExportCard(database) }
            item(key = "set-backup") { BackupCard(database) }
        }
        item(key = "set-scan") { ScanOptionsCard() }
        item(key = "set-listener") { ListenerCard() }
        item(key = "set-keepalive") { KeepAliveCard() }
    }
}

@Composable
private fun DigitsField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { c -> c.isDigit() }.take(6)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ChangePinCard() {
    var show by remember { mutableStateOf(false) }
    var changed by remember { mutableStateOf(false) }
    GlowCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("PIN", style = MaterialTheme.typography.titleMedium)
            Text(
                "There is no PIN recovery, so pick one you will remember.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = { show = true; changed = false }) { Text("Change PIN") }
            if (changed) Text("PIN changed.", color = MaterialTheme.colorScheme.tertiary)
        }
    }
    if (show) {
        ChangePinDialog { ok ->
            show = false
            if (ok) changed = true
        }
    }
}

@Composable
private fun ChangePinDialog(onClose: (Boolean) -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onClose(false) },
        title = { Text("Change PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DigitsField(current, "Current PIN") { current = it }
                DigitsField(newPin, "New PIN (4 to 6 digits)") { newPin = it }
                DigitsField(repeat, "Repeat new PIN") { repeat = it }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                val problem = PinChange.validate(current, newPin, repeat)
                if (problem != null) {
                    error = problem
                } else {
                    busy = true
                    error = null
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { PinStore.verify(ctx, current) }
                        when (result) {
                            is VerifyResult.Ok -> {
                                withContext(Dispatchers.IO) { PinStore.setPin(ctx, newPin) }
                                onClose(true)
                            }
                            is VerifyResult.Wrong -> {
                                busy = false
                                error = if (result.lockedForMs > 0) {
                                    "Wrong PIN. Locked for ${result.lockedForMs / 1000} seconds."
                                } else {
                                    "The current PIN is wrong."
                                }
                            }
                            is VerifyResult.LockedOut -> {
                                busy = false
                                error = "Too many attempts. Try again in ${result.msLeft / 1000 + 1} seconds."
                            }
                            is VerifyResult.NoPin -> {
                                busy = false
                                error = "No PIN is set."
                            }
                        }
                    }
                }
            }) { Text(if (busy) "Checking..." else "Save") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { onClose(false) }) { Text("Cancel") } }
    )
}

@Composable
private fun ProfilesCard(database: AppDatabase) {
    val profiles by remember(database) { database.profileDao().observeAll() }.collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<Profile?>(null) }
    GlowCard(Modifier.fillMaxWidth(), glow = MaterialTheme.colorScheme.secondary) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Profiles", style = MaterialTheme.typography.titleMedium)
            profiles.filter { it.type != ProfileType.TEST }.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.businessName ?: p.type.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (p.type == ProfileType.TILL) "Till ${p.tillNumber ?: "not set"}" else "Personal M-PESA line",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { editing = p }) { Text("Edit") }
                }
            }
            Text(
                "Seal reads one till and one personal line. More tills need SIM matching, which is not built.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    editing?.let { p -> ProfileDialog(database, p) { editing = null } }
}

@Composable
private fun ProfileDialog(database: AppDatabase, profile: Profile, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val isTill = profile.type == ProfileType.TILL
    var name by remember { mutableStateOf(profile.businessName ?: "") }
    var till by remember { mutableStateOf(profile.tillNumber ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(if (isTill) "Edit till" else "Edit personal line") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Name") },
                    singleLine = true
                )
                if (isTill) {
                    OutlinedTextField(
                        value = till,
                        onValueChange = { till = it.filter { c -> c.isDigit() }.take(10) },
                        label = { Text("Till number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val problem = if (isTill) ProfileEdit.validateTill(till) else null
                if (problem != null) {
                    error = problem
                } else {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            database.extrasDao().updateProfile(
                                profile.id,
                                if (isTill) till else profile.tillNumber,
                                ProfileEdit.cleanName(name)
                            )
                        }
                        onDone()
                    }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } }
    )
}

@Composable
private fun ScanOptionsCard() {
    val ctx = LocalContext.current.applicationContext
    var auto by remember { mutableStateOf(AppPrefs.autoScanOnOpen(ctx)) }
    GlowCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Scan when Seal opens", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(checked = auto, onCheckedChange = { auto = it; AppPrefs.setAutoScanOnOpen(ctx, it) })
            }
            Text(
                "This scan is how a payment is recovered if the phone stopped Seal. Turning it off weakens that safety net.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ScanControls(autoRun = false)
        }
    }
}

@Composable
private fun ListenerCard() {
    GlowCard(Modifier.fillMaxWidth(), glow = MaterialTheme.colorScheme.secondary) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Payment listener", style = MaterialTheme.typography.titleMedium)
            ListenerControls()
        }
    }
}
