package com.fitaa.seal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.data.UnparseableMessage
import com.fitaa.seal.sms.IngestPlanner
import com.fitaa.seal.sms.MessageType
import com.fitaa.seal.sms.SignalRule
import com.fitaa.seal.sms.TeachRule
import com.fitaa.seal.sms.teachAndReplay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class TeachData(
    val waiting: List<String>,
    val stored: List<String>,
    val existing: List<SignalRule>
)

private fun typeLabel(t: MessageType): String {
    val base = TeachRule.label(t).replaceFirstChar { it.uppercase() }
    return if (IngestPlanner.needsDatabase(t)) base else "$base (not saved yet)"
}

@Composable
private fun PhraseOption(text: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) scheme.primary.copy(alpha = 0.18f) else scheme.surface)
            .border(1.dp, if (selected) scheme.primary else scheme.surfaceVariant, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) scheme.primary else scheme.onSurface
        )
    }
}

/** Pick a type and 1 to 3 fixed phrases. Seal checks the rule against what it already holds before saving. */
@Composable
fun TeachRuleDialog(database: AppDatabase, message: UnparseableMessage, onDone: (String?) -> Unit) {
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val text = message.rawMessage
    var type by remember { mutableStateOf<MessageType?>(null) }
    val phrases = remember { mutableStateListOf<String>() }
    var custom by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    val data by produceState<TeachData?>(initialValue = null) {
        value = withContext(Dispatchers.IO) {
            val dao = database.taughtRuleDao()
            TeachData(dao.unreviewedTexts(), dao.storedSmsTexts(), TeachRule.toSignalRules(dao.active()))
        }
    }
    val suggestions = remember(text) { TeachRule.suggest(text) }

    val chosen = type
    val loaded = data
    val snapshot = phrases.toList()
    val problem = remember(chosen, snapshot, loaded) {
        if (chosen == null || snapshot.isEmpty()) null
        else TeachRule.validate(chosen, snapshot, text, loaded?.existing.orEmpty())
    }
    val impact = remember(chosen, snapshot, loaded, problem) {
        if (chosen != null && loaded != null && snapshot.isNotEmpty() && problem == null) {
            TeachRule.impact(SignalRule(chosen, snapshot.map { it.trim() }), loaded.waiting, loaded.stored)
        } else null
    }
    val refusal = impact?.let { TeachRule.refusal(it) }
    val canSave = !busy && chosen != null && impact != null && refusal == null

    fun toggle(s: String) {
        if (s in phrases) {
            phrases.remove(s)
            note = null
        } else if (phrases.size < TeachRule.MAX_PHRASES) {
            phrases.add(s)
            note = null
        } else {
            note = "Three phrases is the most."
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDone(null) },
        title = { Text("Teach rule") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text.take(300), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                Text("What kind of message is this?", style = MaterialTheme.typography.labelLarge)
                Box {
                    OutlinedButton(onClick = { menuOpen = true }) {
                        Text(chosen?.let { typeLabel(it) } ?: "Pick a type")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        MessageType.entries.filter { it != MessageType.UNKNOWN }.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(typeLabel(t)) },
                                onClick = { type = t; menuOpen = false }
                            )
                        }
                    }
                }
                Text("Tap 1 to 3 fixed phrases", style = MaterialTheme.typography.labelLarge)
                if (suggestions.isEmpty()) {
                    Text(
                        "No fixed wording found. Copy a phrase from the message and paste it below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                suggestions.forEach { s -> PhraseOption(s, s in phrases) { toggle(s) } }
                OutlinedTextField(
                    value = custom,
                    onValueChange = { custom = it.take(80).replace("\n", " ") },
                    label = { Text("Or paste your own phrase") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = {
                    val c = custom.trim()
                    if (c.isNotEmpty() && c !in phrases) {
                        toggle(c)
                        custom = ""
                    }
                }) { Text("Add phrase") }
                snapshot.forEach { p ->
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text("\u2022 $p", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { phrases.remove(p) }) { Text("Remove") }
                    }
                }
                val shown = problem ?: refusal
                if (shown != null) {
                    Text(shown, style = MaterialTheme.typography.bodySmall, color = scheme.error)
                } else if (impact != null) {
                    Text(
                        "This rule will recognise ${impact.matchesWaiting} waiting message(s). Seal replays them now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.tertiary
                    )
                }
                note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.error) }
                if (chosen != null) {
                    Text(
                        if (IngestPlanner.needsDatabase(chosen))
                            "A message is saved only if Seal can read its fields. Others stay in Unparsed with a new reason."
                        else
                            "Seal does not store this kind yet. The message is recognised and marked reviewed, nothing more.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = canSave, onClick = {
                if (chosen != null) {
                    busy = true
                    scope.launch {
                        val result = try {
                            withContext(Dispatchers.IO) { teachAndReplay(database, chosen, phrases.toList()) }
                        } catch (t: Throwable) {
                            "Teach failed: ${t.message}"
                        }
                        onDone(result)
                    }
                }
            }) { Text(if (busy) "Working..." else "Save rule") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { onDone(null) }) { Text("Cancel") } }
    )
}
