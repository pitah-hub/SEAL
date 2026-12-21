package com.fitaa.seal

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.DatabaseProvider
import com.fitaa.seal.data.MessageSignature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Turns hundreds of quarantined texts into a short list of KINDS with counts and one
 * sample each. Long-press to copy a sample. Redact names and numbers before sharing.
 */
@Composable
fun QuarantineDigest() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }

    Button(enabled = !busy, onClick = {
        busy = true
        scope.launch {
            lines = try {
                val texts = withContext(Dispatchers.IO) {
                    DatabaseProvider.get(context).unparseableDao().unreviewed().map { it.rawMessage }
                }
                val d = MessageSignature.digest(texts, top = 15)
                listOf("${d.totalMessages} quarantined messages, ${d.totalKinds} kinds. Biggest kinds:") +
                    d.top.map { "${it.count} x  \"${it.signature}\"\n   e.g. ${it.sample.take(300)}" }
            } catch (t: Throwable) {
                listOf("Digest failed: ${t.message}")
            }
            busy = false
        }
    }) { Text(if (busy) "Working..." else "Quarantine digest") }

    SelectionContainer {
        Column {
            lines.forEach {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
