package com.fitaa.seal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.data.CashFlow
import com.fitaa.seal.data.DailyTotals
import com.fitaa.seal.data.DatabaseProvider
import com.fitaa.seal.data.DesignText
import com.fitaa.seal.data.FlowScope
import com.fitaa.seal.data.NetTrend
import com.fitaa.seal.data.NetWorthItem
import com.fitaa.seal.data.NetWorthKind
import com.fitaa.seal.data.NetWorthMath
import com.fitaa.seal.data.NetWorthSnapshot
import com.fitaa.seal.data.Period
import com.fitaa.seal.data.Periods
import com.fitaa.seal.data.ProfileType
import com.fitaa.seal.data.Suggestion
import com.fitaa.seal.data.TransactionType
import com.fitaa.seal.data.TrendDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun NetWorthScreen() {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val db by produceState<AppDatabase?>(initialValue = null) { value = DatabaseProvider.get(ctx) }
    val database = db

    var suggestions by remember { mutableStateOf<List<Suggestion>>(emptyList()) }
    var monthlyEssentials by remember { mutableStateOf(0.0) }
    var explanation by remember { mutableStateOf<String?>(null) }
    var formFor by remember { mutableStateOf<NetWorthItem?>(null) }
    var showForm by remember { mutableStateOf(false) }

    if (database == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Loading...") }
        return
    }

    val scheme = MaterialTheme.colorScheme
    val netItems by remember(database) { database.netWorthDao().observeItems() }.collectAsState(initial = emptyList())
    val snapshots by remember(database) { database.netWorthDao().observeSnapshots(6) }.collectAsState(initial = emptyList())
    val totals = NetWorthMath.totals(netItems)
    val zone = ZoneId.systemDefault()
    val moneyGreen = Color(0xFF22C55E)

    // Net worth at each check-in, oldest first, for the arrow and the sparkline.
    val history = snapshots.reversed().map { it.assets - it.liabilities }
    val trend = NetTrend.of(history + totals.net)
    val trendColor = when (trend) {
        TrendDirection.UP -> moneyGreen
        TrendDirection.DOWN -> scheme.error
        TrendDirection.FLAT -> scheme.onSurfaceVariant
    }

    // Refresh the SMS-based suggestions and the monthly essentials whenever the items change.
    LaunchedEffect(database, netItems) {
        val loaded = withContext(Dispatchers.IO) {
            val profiles = database.profileDao().getAll().filter { it.type != ProfileType.TEST }
            val dao = database.transactionDao()
            val personal = profiles.firstOrNull { it.type == ProfileType.PERSONAL }
            val till = profiles.firstOrNull { it.type == ProfileType.TILL }
            val found = NetWorthMath.suggestions(
                wallet = personal?.let { dao.latestWithBalance(it.id) },
                till = till?.let { dao.latestWithBalance(it.id) },
                mshwari = dao.latestWithOtherBalance(TransactionType.MSHWARI_TO_MPESA),
                fuliza = dao.latestWithOtherBalance(TransactionType.FULIZA_DRAW)
            )
            // only suggest what is missing or different from what you already entered
            val fresh = found.filter { s ->
                val existing = netItems.firstOrNull { it.kind == s.kind }
                existing == null || kotlin.math.abs(existing.value - s.value) > 0.5
            }
            val (s, e) = Periods.range(Period.LAST_30_DAYS, LocalDate.now(), zone)
            val rows = dao.betweenAll(s, e)
            val types = profiles.associate { it.id to it.type }
            val codes = database.reportDao().transferCodes().toSet()
            fresh to CashFlow.compute(rows, types, codes, FlowScope.COMBINED).essential
        }
        suggestions = loaded.first
        monthlyEssentials = loaded.second
    }

    fun applySuggestion(s: Suggestion) {
        scope.launch {
            withContext(Dispatchers.IO) {
                val dao = database.netWorthDao()
                val now = System.currentTimeMillis()
                val existing = dao.firstOfKind(s.kind)
                if (existing != null) dao.updateItem(existing.copy(value = s.value, updatedAt = now))
                else dao.insertItem(NetWorthItem(name = s.name, kind = s.kind, value = s.value, updatedAt = now))
            }
        }
    }

    fun checkIn() {
        scope.launch {
            explanation = withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                val previous = snapshots.firstOrNull()
                database.netWorthDao().insertSnapshot(
                    NetWorthSnapshot(takenAt = now, assets = totals.assets, liabilities = totals.liabilities)
                )
                if (previous == null) {
                    "First check-in saved. Do another one next week or month and I will show how your net worth moved."
                } else {
                    val profiles = database.profileDao().getAll().filter { it.type != ProfileType.TEST }
                    val rows = database.transactionDao().betweenAll(previous.takenAt, now)
                    val codes = database.reportDao().transferCodes().toSet()
                    val surplus = CashFlow.compute(rows, profiles.associate { it.id to it.type }, codes, FlowScope.COMBINED).surplus
                    NetWorthMath.describe(NetWorthMath.explain(previous, totals.net, surplus))
                }
            }
        }
    }

    val assets = netItems.filter { it.kind.isAsset }
    val debts = netItems.filter { !it.kind.isAsset }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "assets-header") { ScreenHeader("Assets") }
        item(key = "assets-fuliza") { FulizaCard(database, netItems) }
        item(key = "assets-hero") {
            GlowCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Net worth", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TrendArrow(trend, trendColor, Modifier.size(28.dp))
                    }
                    Text(
                        DailyTotals.ksh(totals.net),
                        style = MaterialTheme.typography.displaySmall,
                        color = if (totals.net >= 0) moneyGreen else scheme.error
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Text("You own", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        Text(DailyTotals.ksh(totals.assets), style = MaterialTheme.typography.bodyMedium, color = moneyGreen)
                    }
                    Row(Modifier.fillMaxWidth()) {
                        Text("You owe", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        Text(DailyTotals.ksh(totals.liabilities), style = MaterialTheme.typography.bodyMedium)
                    }
                    val months = NetWorthMath.monthsOfEssentials(NetWorthMath.liquidAssets(netItems), monthlyEssentials)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InfoIcon(scheme.primary, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (months == null) "Tag some essential spending to see how many months your cash would last."
                            else "Your liquid money covers about ${String.format(java.util.Locale.US, "%.1f", months)} months of essentials.",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        "What you own minus what you owe, typed by you. It is never added up from transactions.",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }
        if (suggestions.isNotEmpty()) {
            item(key = "assets-sms-title") { Text("From your SMS", style = MaterialTheme.typography.titleMedium) }
            item(key = "assets-sms") {
                GlowCard(Modifier.fillMaxWidth(), glow = scheme.primary) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        suggestions.forEach { s ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconBubble(kindEmoji(s.kind), scheme.primary, Modifier.size(40.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(s.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                                        Text(
                                            DailyTotals.ksh(s.value) + (s.asOf?.let { ", as of " + DesignText.shortDate(it, zone) } ?: ""),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant
                                        )
                                    }
                                    SolidPill("Use", true, { applySuggestion(s) })
                                }
                                s.caveat?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "assets-own-title") { Text("What you own", style = MaterialTheme.typography.titleMedium) }
        item(key = "assets-own") {
            GlowCard(Modifier.fillMaxWidth(), glow = scheme.surfaceVariant) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    if (assets.isEmpty()) {
                        Text("Nothing added yet.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                    assets.forEach { a -> ItemRow(a, moneyGreen) { formFor = a; showForm = true } }
                }
            }
        }
        item(key = "assets-owe-title") { Text("What you owe", style = MaterialTheme.typography.titleMedium) }
        item(key = "assets-owe") {
            GlowCard(Modifier.fillMaxWidth(), glow = scheme.surfaceVariant) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    if (debts.isEmpty()) {
                        Text("Nothing added yet.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                    debts.forEach { d -> ItemRow(d, null) { formFor = d; showForm = true } }
                }
            }
        }
        item(key = "assets-actions") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GradientButton("Add item", { formFor = null; showForm = true }, Modifier.weight(1f))
                OutlinedButton(onClick = { checkIn() }, modifier = Modifier.weight(1f)) { Text("Save check-in", maxLines = 1) }
            }
        }
        explanation?.let { text ->
            item(key = "assets-explain") {
                GlowCard(Modifier.fillMaxWidth(), glow = scheme.tertiary) {
                    Text(text, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (snapshots.isNotEmpty()) {
            item(key = "assets-history") {
                GlowCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Check-in history", style = MaterialTheme.typography.titleMedium)
                            snapshots.forEach { s ->
                                Row(Modifier.fillMaxWidth()) {
                                    Text(
                                        DesignText.dateLabel(s.takenAt, zone),
                                        Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant
                                    )
                                    Text(DailyTotals.ksh(s.assets - s.liabilities), style = MaterialTheme.typography.bodySmall, color = if (s.assets >= s.liabilities) moneyGreen else scheme.error)
                                }
                            }
                        }
                        if (history.size >= 2) {
                            Spacer(Modifier.width(12.dp))
                            Sparkline(history, moneyGreen, Modifier.size(width = 110.dp, height = 64.dp))
                        }
                    }
                }
            }
        }
    }

    if (showForm) {
        ItemDialog(database, formFor) { showForm = false; formFor = null }
    }
}

@Composable
private fun ItemRow(item: NetWorthItem, moneyColor: Color?, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBubble(kindEmoji(item.kind), if (item.kind.isAsset) scheme.primary else scheme.secondary, Modifier.size(36.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            if (item.name != item.kind.label) {
                Text(item.kind.label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
            }
        }
        Text(DailyTotals.ksh(item.value), style = MaterialTheme.typography.bodyLarge, color = moneyColor ?: scheme.onSurface)
    }
}

@Composable
private fun ItemDialog(database: AppDatabase, existing: NetWorthItem?, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf(existing?.kind ?: NetWorthKind.CASH) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var valueText by remember { mutableStateOf(existing?.value?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "") }
    var menuOpen by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(if (existing == null) "Add item" else "Edit item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedButton(onClick = { menuOpen = true }) { Text(kind.label) }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        NetWorthKind.values().forEach { k ->
                            DropdownMenuItem(
                                text = { Text((if (k.isAsset) "Own: " else "Owe: ") + k.label) },
                                onClick = { kind = k; menuOpen = false }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Name (optional)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = valueText,
                    onValueChange = { valueText = it.filter { c -> c.isDigit() || c == '.' }.take(14) },
                    label = { Text("Value in KES") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val v = valueText.toDoubleOrNull()
                if (v == null || v < 0.0) {
                    error = "Enter a value, zero or more."
                } else {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            val dao = database.netWorthDao()
                            val now = System.currentTimeMillis()
                            val finalName = name.trim().ifBlank { kind.label }
                            if (existing == null) dao.insertItem(NetWorthItem(name = finalName, kind = kind, value = v, updatedAt = now))
                            else dao.updateItem(existing.copy(name = finalName, kind = kind, value = v, updatedAt = now))
                        }
                        onDone()
                    }
                }
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (existing != null) {
                    TextButton(onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { database.netWorthDao().deleteItem(existing) }
                            onDone()
                        }
                    }) { Text("Delete") }
                }
                TextButton(onClick = onDone) { Text("Cancel") }
            }
        }
    )
}
