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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.data.DatabaseProvider
import com.fitaa.seal.data.ParsingRule
import com.fitaa.seal.data.UnparseableMessage
import com.fitaa.seal.sms.MessageType
import com.fitaa.seal.sms.SmsParser
import com.fitaa.seal.sms.TaughtRules
import com.fitaa.seal.sms.TeachRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The rules you taught, kept at the top so they are never buried under the message cards. */
@Composable
private fun TaughtRulesCard(rules: List<ParsingRule>, onRemove: (ParsingRule) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var confirmId by remember { mutableStateOf<Long?>(null) }
    GlowCard(Modifier.fillMaxWidth(), glow = MaterialTheme.colorScheme.tertiary) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Rules you taught (${rules.size})", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { open = !open; confirmId = null }) { Text(if (open) "Hide" else "Show") }
            }
            if (open) {
                rules.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.messageType.replace('_', ' ').lowercase(), style = MaterialTheme.typography.titleSmall)
                            Text(
                                TeachRule.decode(r.signalPhrase).joinToString("  +  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (confirmId == r.id) {
                            TextButton(onClick = { onRemove(r); confirmId = null }) {
                                Text("Sure?", color = MaterialTheme.colorScheme.error)
                            }
                        } else {
                            TextButton(onClick = { confirmId = r.id }) { Text("Remove") }
                        }
                    }
                }
                Text(
                    "Removing a rule stops it matching new messages. Messages it already saved stay saved.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** The quarantine pile: texts from an M-Pesa sender that matched no rule, plus the rules you taught. */
@Composable
fun UnparsedScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val db by produceState<AppDatabase?>(initialValue = null) { value = DatabaseProvider.get(ctx) }
    val database = db
    var teaching by remember { mutableStateOf<UnparseableMessage?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    if (database == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Loading...") }
        return
    }

    val items by remember(database) { database.unparseableDao().observeUnreviewed() }.collectAsState(initial = emptyList())
    val taught by remember(database) { database.taughtRuleDao().observeAll() }.collectAsState(initial = emptyList())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "unparsed-back") { TextButton(onClick = onBack) { Text("Back") } }
        item(key = "unparsed-header") { ScreenHeader("Unparsed") { UnparsedBadge(items.size) {} } }
        item(key = "unparsed-summary") {
            GlowCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    InboxIcon(MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (items.isEmpty()) "Nothing needs a look" else "${items.size} messages need a look",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
        if (taught.isNotEmpty()) {
            item(key = "unparsed-taught") {
                TaughtRulesCard(taught) { rule ->
                    scope.launch(Dispatchers.IO) {
                        database.taughtRuleDao().delete(rule.id)
                        TaughtRules.invalidate()
                    }
                }
            }
        }
        notice?.let { n ->
            item(key = "unparsed-notice") {
                GlowCard(Modifier.fillMaxWidth(), glow = MaterialTheme.colorScheme.tertiary) {
                    Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(n, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { notice = null }) { Text("OK") }
                    }
                }
            }
        }
        items(items, key = { "msg-${it.id}" }) { m ->
            val recognised = remember(m.id) { SmsParser.classify(m.rawMessage) != MessageType.UNKNOWN }
            GlowCard(Modifier.fillMaxWidth(), glow = MaterialTheme.colorScheme.secondary) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(m.sender ?: "unknown sender", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TagChip(m.reason ?: "no matching rule", MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    SelectionContainer {
                        Text(m.rawMessage.take(500), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (recognised) {
                        Text(
                            "Seal already recognises this kind but cannot read all of its fields. That needs a coded parser from a real sample, so Teach rule is off.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch(Dispatchers.IO) { database.unparseableDao().markReviewed(m.id) }
                            }
                        ) { Text("Mark reviewed") }
                        Button(
                            modifier = Modifier.weight(1f),
                            enabled = !recognised,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            onClick = { teaching = m }
                        ) { Text("Teach rule") }
                    }
                }
            }
        }
        item(key = "unparsed-hint") {
            Text(
                "Long-press a message to copy it. Teach rule only teaches Seal what kind of message it is.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }

    teaching?.let { m ->
        TeachRuleDialog(database, m) { result ->
            teaching = null
            if (result != null) notice = result
        }
    }
}
