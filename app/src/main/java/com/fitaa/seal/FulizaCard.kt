package com.fitaa.seal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.data.DailyTotals
import com.fitaa.seal.data.FulizaPayoff
import com.fitaa.seal.data.NetWorthItem
import com.fitaa.seal.data.NetWorthKind
import kotlinx.coroutines.launch

/** Records a repayment you made. It never pays Safaricom. */
@Composable
internal fun FulizaCard(database: AppDatabase, items: List<NetWorthItem>) {
    val debt = items.firstOrNull { it.kind == NetWorthKind.FULIZA && it.value > 0 } ?: return
    val sources = items.filter {
        (it.kind == NetWorthKind.MPESA_WALLET || it.kind == NetWorthKind.TILL_FLOAT) && it.value > 0
    }
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<NetWorthItem?>(null) }
    var text by remember { mutableStateOf("") }

    GlowCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Fuliza owed: ${DailyTotals.ksh(debt.value)}", style = MaterialTheme.typography.titleMedium)
            Text(
                if (sources.isEmpty()) "Add your M-PESA wallet or till float to record a repayment."
                else "Repaid some? Choose where the money came from.",
                style = MaterialTheme.typography.bodySmall
            )
            sources.forEach { s ->
                OutlinedButton(onClick = {
                    source = s
                    text = String.format(java.util.Locale.US, "%.2f", minOf(debt.value, s.value))
                }) { Text("${s.name}: ${DailyTotals.ksh(s.value)}") }
            }
        }
    }

    val from = source ?: return
    val result = text.toDoubleOrNull()?.let { FulizaPayoff.apply(debt.value, from.value, it) }
    AlertDialog(
        onDismissRequest = { source = null },
        title = { Text("Record Fuliza repayment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Amount repaid (KSh)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                result?.let {
                    Text("Fuliza left: ${DailyTotals.ksh(it.debtLeft)}. ${from.name} left: ${DailyTotals.ksh(it.sourceLeft)}.")
                }
                Text(
                    "If ${from.name} already shows the balance after repaying, edit the Fuliza amount by hand instead.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(enabled = result != null, onClick = {
                val r = result ?: return@TextButton
                source = null
                scope.launch {
                    val dao = database.netWorthDao()
                    val now = System.currentTimeMillis()
                    dao.updateItem(debt.copy(value = r.debtLeft, updatedAt = now))
                    dao.updateItem(from.copy(value = r.sourceLeft, updatedAt = now))
                }
            }) { Text("Confirm") }
        },
        dismissButton = { TextButton(onClick = { source = null }) { Text("Cancel") } }
    )
}
