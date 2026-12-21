package com.fitaa.seal

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.fitaa.seal.data.DatabaseProvider
import com.fitaa.seal.data.Profile
import com.fitaa.seal.data.ProfileType
import com.fitaa.seal.data.Transaction
import com.fitaa.seal.data.TransactionStatus
import com.fitaa.seal.data.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "SealTest"
private const val TEST_A = "__TEST_A__"
private const val TEST_B = "__TEST_B__"

/** Diagnostics. The old harness lives on here so every test stays available. */
@Composable
fun DevToolsScreen(onBack: (() -> Unit)? = null) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val lines = remember { mutableStateListOf<String>() }
    var running by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        if (onBack != null) TextButton(onClick = onBack) { Text("Back") }
        Text("Seal: dev tools", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        SmsPermissionRow()
        Spacer(Modifier.height(12.dp))
        ScanControls(autoRun = false)
        Spacer(Modifier.height(12.dp))
        ListenerControls()
        Spacer(Modifier.height(12.dp))
        ExitReasonsPanel()
        Spacer(Modifier.height(12.dp))
        QuarantineViewer()
        Spacer(Modifier.height(12.dp))
        QuarantineDigest()
        Spacer(Modifier.height(12.dp))
        Button(
            enabled = !running,
            onClick = {
                running = true
                lines.clear()
                scope.launch {
                    try {
                        runDbTest(context) { msg ->
                            Log.d(TAG, msg)
                            lines.add(msg)
                        }
                    } catch (t: Throwable) {
                        Log.e(TAG, "TEST CRASHED", t)
                        lines.add("CRASH CAUGHT: ${t::class.java.simpleName}: ${t.message}")
                    } finally {
                        running = false
                    }
                }
            }
        ) { Text(if (running) "Running..." else "Run DB test") }
        Spacer(Modifier.height(12.dp))
        lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
fun SmsPermissionRow() {
    val context = LocalContext.current
    fun isGrantedNow() = ContextCompat.checkSelfPermission(
        context, Manifest.permission.RECEIVE_SMS
    ) == PackageManager.PERMISSION_GRANTED

    var granted by remember { mutableStateOf(isGrantedNow()) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted = it }

    Text("RECEIVE_SMS: ${if (granted) "granted" else "not granted"}")
    if (!granted) {
        Spacer(Modifier.height(8.dp))
        Button(onClick = { launcher.launch(Manifest.permission.RECEIVE_SMS) }) {
            Text("Grant SMS permission")
        }
    }
}

/** Shows the quarantine pile, with text you can long-press and copy. */
@Composable
fun QuarantineViewer() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }

    Button(onClick = {
        scope.launch {
            lines = try {
                val rows = withContext(Dispatchers.IO) {
                    DatabaseProvider.get(context).unparseableDao().unreviewed().take(10)
                }
                if (rows.isEmpty()) listOf("Quarantine is empty")
                else rows.map { "#${it.id} from ${it.sender} (${it.reason})\n${it.rawMessage.take(400)}" }
            } catch (t: Throwable) {
                listOf("Could not read quarantine: ${t.message}")
            }
        }
    }) { Text("Show quarantined messages") }
    SelectionContainer {
        Column {
            lines.forEach {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private suspend fun runDbTest(context: Context, log: (String) -> Unit) {
    var failures = 0
    fun report(name: String, pass: Boolean, detail: String = "") {
        if (!pass) failures++
        log("${if (pass) "PASS" else "FAIL"}  $name${if (detail.isNotEmpty()) "  ($detail)" else ""}")
    }

    log("Opening database...")
    val db = DatabaseProvider.get(context)
    val profiles = db.profileDao()
    val txns = db.transactionDao()

    // Test profiles are TEST type on purpose: they never count as a till or personal profile.
    val a = profiles.getAll().firstOrNull { it.businessName == TEST_A }?.id
        ?: profiles.insert(Profile(businessName = TEST_A, type = ProfileType.TEST))
    val b = profiles.getAll().firstOrNull { it.businessName == TEST_B }?.id
        ?: profiles.insert(Profile(businessName = TEST_B, type = ProfileType.TEST))
    report("test profiles ready", a > 0 && b > 0, "a=$a b=$b")

    val code = "T" + System.currentTimeMillis().toString().takeLast(9)
    fun sample(profileId: Long) = Transaction(
        profileId = profileId,
        code = code,
        type = TransactionType.TILL_RECEIVED,
        amount = 10.0,
        counterpartyName = "TEST",
        date = "01/12/26",
        time = "9:00 AM",
        rawMessage = "test message"
    )

    val first = txns.insert(sample(a))
    report("insert new code", first > 0, "rowId=$first")
    val dup = txns.insert(sample(a))
    report("duplicate code, same profile is rejected", dup == -1L, "rowId=$dup")
    val other = txns.insert(sample(b))
    report("same code, different profile is allowed", other > 0, "rowId=$other")

    txns.setStatus(first, TransactionStatus.INITIATED)
    val reread = txns.findByCode(a, code)
    report("status update persists", reread?.status == TransactionStatus.INITIATED, "status=${reread?.status}")

    withContext(Dispatchers.IO) {
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
    }
    val header = withContext(Dispatchers.IO) {
        val f = context.getDatabasePath("seal.db")
        if (!f.exists() || f.length() < 16) null
        else f.inputStream().use { s -> ByteArray(15).also { s.read(it) } }
    }
    when {
        header == null -> log("INCONCLUSIVE  encryption header check (file empty or missing)")
        String(header, Charsets.ISO_8859_1) == "SQLite format 3" ->
            report("database file is encrypted", false, "header is plaintext SQLite")
        else -> report("database file is encrypted", true, "header is not plaintext")
    }

    log("Quarantine rows (unreviewed): ${db.unparseableDao().unreviewedCount()}")
    val till = profiles.getAll().firstOrNull { it.type == ProfileType.TILL }
    if (till == null) {
        log("No till profile yet")
    } else {
        log("Latest till transactions (${till.tillNumber ?: "no number"}):")
        txns.recent(till.id, 5).forEach {
            log("  ${it.code}  KSh${it.amount}  ${it.counterpartyName ?: "-"}  ${it.date} ${it.time}")
        }
    }
    log(if (failures == 0) "ALL CHECKS PASSED" else "$failures CHECK(S) FAILED")
}
