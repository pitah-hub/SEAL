package com.fitaa.seal

import android.content.pm.ApplicationInfo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.Allocation
import com.fitaa.seal.data.AllocationRepository
import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.data.DatabaseProvider
import com.fitaa.seal.data.FrictionPolicy
import com.fitaa.seal.data.Percents
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Rules tab: Settings link, savings and reinvestment sliders side by side, projected balances,
 * the friction lock, then Unparsed, the inbox scan and dev tools.
 */
@Composable
fun RulesScreen(onOpenUnparsed: () -> Unit, onOpenDev: () -> Unit, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val db by produceState<AppDatabase?>(initialValue = null) { value = DatabaseProvider.get(ctx) }
    val database = db
    val ui = rememberAllocationUi(database)
    val unparsed by remember(database) {
        database?.reportDao()?.observeUnreviewedCount() ?: flowOf(0)
    }.collectAsState(initial = 0)
    val scope = rememberCoroutineScope()
    val repo = remember(database) { database?.let { AllocationRepository(it) } }

    val debuggable = (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    val coolOff = FrictionPolicy.coolOffMillis(debuggable)

    val till = ui.till
    val pending = ui.pending
    // The sliders hold a draft. They reset whenever the saved values change.
    var savings by remember(till?.id, till?.savingsPercent) { mutableIntStateOf(till?.savingsPercent ?: 0) }
    var reinvest by remember(till?.id, till?.reinvestPercent) { mutableIntStateOf(till?.reinvestPercent ?: 0) }
    var reason by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    val old = Percents(till?.savingsPercent ?: 0, till?.reinvestPercent ?: 0)
    val draft = Percents(savings, reinvest)
    val decision = FrictionPolicy.decide(old, draft)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "rules-header") { ScreenHeader("Rules") }

        item(key = "rules-settings") {
            GlowCard(Modifier.fillMaxWidth().clickable(onClick = onOpenSettings), glow = MaterialTheme.colorScheme.tertiary) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Settings", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Fingerprint, PIN, export, backup, daily summary",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onOpenSettings) { Text("Open") }
                }
            }
        }

        if (till == null) {
            item(key = "rules-no-till") {
                GlowCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Allocation & discipline", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "No till profile yet. Finish setup, then open this tab again.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            item(key = "rules-sliders") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PercentSliderCard(
                            title = "Savings %",
                            percent = savings,
                            monthly = Allocation.monthlyEstimate(ui.last30Profit, savings),
                            accent = MaterialTheme.colorScheme.primary,
                            enabled = pending == null,
                            onChange = { v ->
                                savings = v.coerceIn(0, 100 - reinvest)
                                message = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                        PercentSliderCard(
                            title = "Reinvestment %",
                            percent = reinvest,
                            monthly = Allocation.monthlyEstimate(ui.last30Profit, reinvest),
                            accent = MaterialTheme.colorScheme.secondary,
                            enabled = pending == null,
                            onChange = { v ->
                                reinvest = v.coerceIn(0, 100 - savings)
                                message = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        "Share of each day's till profit. Monthly estimates use your last 30 days.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item(key = "rules-projected") {
                ProjectedBalancesCard(
                    totals = ui.totals,
                    projected = Allocation.projected(ui.totals, ui.last30Profit, savings, reinvest)
                )
            }
            item(key = "rules-friction") {
                FrictionLockCard(
                    decision = decision,
                    pending = pending,
                    coolOffMs = coolOff,
                    reason = reason,
                    message = message,
                    onReason = { reason = it },
                    onApply = {
                        scope.launch {
                            message = repo?.applyNow(till.id, draft, System.currentTimeMillis())
                        }
                    },
                    onRequest = {
                        scope.launch {
                            val err = repo?.requestLowering(till.id, draft, reason, System.currentTimeMillis(), coolOff)
                            message = err
                            if (err == null) {
                                savings = till.savingsPercent
                                reinvest = till.reinvestPercent
                                reason = ""
                            }
                        }
                    },
                    onConfirm = {
                        if (pending != null) {
                            scope.launch { message = repo?.confirmPending(pending.id, System.currentTimeMillis()) }
                        }
                    },
                    onCancel = {
                        if (pending != null) {
                            scope.launch {
                                repo?.cancelPending(pending.id)
                                message = null
                                reason = ""
                            }
                        }
                    }
                )
            }
        }

        item(key = "rules-unparsed") {
            GlowCard(Modifier.fillMaxWidth().clickable(onClick = onOpenUnparsed), glow = MaterialTheme.colorScheme.secondary) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    InboxIcon(MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(12.dp))
                    Text("Unparsed messages", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    CountBadge(unparsed)
                    Spacer(Modifier.width(8.dp))
                    ChevronIcon(MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item(key = "rules-inbox") {
            GlowCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Inbox", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Seal rescans your messages every time you open it, so a payment is never lost if the phone stopped the app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ScanControls(autoRun = false)
                }
            }
        }
        item(key = "rules-dev") { TextButton(onClick = onOpenDev) { Text("Dev tools") } }
    }
}
