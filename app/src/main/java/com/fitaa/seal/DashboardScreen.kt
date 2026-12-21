package com.fitaa.seal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.Allocation
import com.fitaa.seal.data.AllocationRepository
import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.data.CashFlow
import com.fitaa.seal.data.ChartAxis
import com.fitaa.seal.data.DailySeries
import com.fitaa.seal.data.DailyTotals
import com.fitaa.seal.data.DatabaseProvider
import com.fitaa.seal.data.FlowScope
import com.fitaa.seal.data.Period
import com.fitaa.seal.data.Periods
import com.fitaa.seal.data.ProfileType
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

@Composable
fun UnparsedBadge(count: Int, onClick: () -> Unit) {
    val tint = MaterialTheme.colorScheme.secondary
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.22f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InboxIcon(tint)
        Spacer(Modifier.width(6.dp))
        Text(if (count > 0) "Unparsed $count" else "Unparsed", style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

private fun periodChip(p: Period) = when (p) {
    Period.TODAY -> "Today"
    Period.LAST_7_DAYS -> "7D"
    Period.LAST_30_DAYS -> "30D"
    Period.THIS_MONTH -> "Month"
}

private fun inView(view: FlowScope, type: ProfileType?) = when (view) {
    FlowScope.TILL -> type == ProfileType.TILL
    FlowScope.PERSONAL -> type == ProfileType.PERSONAL
    FlowScope.COMBINED -> type == ProfileType.TILL || type == ProfileType.PERSONAL
}

@Composable
fun DashboardScreen(onOpenUnparsed: () -> Unit, onOpenSettings: () -> Unit, onViewAll: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val db by produceState<AppDatabase?>(initialValue = null) { value = DatabaseProvider.get(ctx) }
    val database = db
    var view by remember { mutableStateOf(FlowScope.TILL) }
    var period by remember { mutableStateOf(Period.TODAY) }
    var showGaps by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (database == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Loading...") }
        return
    }

    val scheme = MaterialTheme.colorScheme
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now()
    val periodRange = remember(period, today) { Periods.range(period, today, zone) }
    val chartStart = remember(today) { Periods.range(Period.LAST_7_DAYS, today, zone).first }
    val loadStart = minOf(periodRange.first, chartStart)
    val loaded by remember(loadStart, periodRange.second) {
        database.reportDao().observeAllBetween(loadStart, periodRange.second)
    }.collectAsState(initial = emptyList())
    val profiles by remember(database) { database.profileDao().observeAll() }.collectAsState(initial = emptyList())
    val transferCodes by remember(database) {
        database.reportDao().observeTransferCodes()
    }.collectAsState(initial = emptyList())
    val unparsed by remember(database) {
        database.reportDao().observeUnreviewedCount()
    }.collectAsState(initial = 0)
    val ui = rememberAllocationUi(database)
    val repo = remember(database) { AllocationRepository(database) }

    val types = profiles.associate { it.id to it.type }
    val codes = transferCodes.toSet()
    val periodRows = loaded.filter { it.timestamp >= periodRange.first && it.timestamp < periodRange.second }
    val result = CashFlow.compute(periodRows, types, codes, view)
    val series = DailySeries.lastDays(loaded, types, codes, view, today, zone, 7)
    val latest = periodRows.filter { inView(view, types[it.profileId]) }.maxByOrNull { it.timestamp }
    
    val tillProfile = profiles.firstOrNull { it.type == ProfileType.TILL }
    val userName = tillProfile?.businessName?.split(" ")?.firstOrNull() ?: ""
    val hour = LocalTime.now().hour
    val greetingPrefix = when {
        hour in 5..11 -> "Good morning"
        hour in 12..16 -> "Good afternoon"
        hour in 17..21 -> "Good evening"
        else -> "Good night"
    }
    val greeting = if (userName.isNotEmpty()) "$greetingPrefix, $userName" else greetingPrefix

    val heroLabel = when (view) {
        FlowScope.TILL -> "Net profit"
        FlowScope.PERSONAL -> "Surplus"
        FlowScope.COMBINED -> "Net"
    }
    val palette = listOf(scheme.primary, scheme.secondary, scheme.tertiary, Color(0xFF38BDF8))

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "dash-header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SealLogo(Modifier.size(44.dp))
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(greeting, style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant)
                    Text("Seal", style = MaterialTheme.typography.headlineSmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    UnparsedBell(unparsed, onOpenUnparsed)
                    SettingsBell(onOpenSettings)
                }
            }
        }
        item(key = "dash-scope") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(scheme.surface)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FlowScope.values().forEach { sc ->
                    DotPill(
                        text = if (sc == FlowScope.TILL) "Till #1" else sc.label,
                        selected = view == sc,
                        showDot = sc == FlowScope.TILL,
                        onClick = { view = sc },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        item(key = "dash-period") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Period.values().forEach {
                    SolidPill(periodChip(it), period == it, { period = it }, Modifier.weight(1f))
                }
            }
        }
        item(key = "dash-hero") {
            GlowCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            heroLabel,
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurfaceVariant
                        )
                        if (view == FlowScope.TILL) ReconcileBadge(ui.balance) { showGaps = true }
                    }
                    Text(
                        DailyTotals.ksh(result.surplus),
                        style = MaterialTheme.typography.displaySmall,
                        color = if (result.surplus >= 0) scheme.onSurface else scheme.error
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("\u2191 Money in", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                            Text(DailyTotals.ksh(result.moneyIn), style = MaterialTheme.typography.titleMedium, color = scheme.primary)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("\u2193 Money out", style = MaterialTheme.typography.labelLarge, color = scheme.secondary)
                            Text(DailyTotals.ksh(result.moneyOut), style = MaterialTheme.typography.titleMedium, color = scheme.secondary)
                        }
                    }
                }
            }
        }
        if (view == FlowScope.TILL && ui.till != null) {
            item(key = "dash-allocation") {
                AllocationDashboardCard(ui) {
                    val t = ui.till
                    if (t != null) {
                        scope.launch {
                            repo.confirmSetAside(
                                t.id,
                                ui.dayKey,
                                Allocation.suggestedForDay(ui.todayProfit, t.savingsPercent, t.reinvestPercent),
                                System.currentTimeMillis()
                            )
                        }
                    }
                }
            }
        }
        item(key = "dash-chart") {
            GlowCard(Modifier.fillMaxWidth(), glow = scheme.secondary) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Daily profit", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text("Last 7 days", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                    val maxAbs = series.maxOfOrNull { abs(it.net) } ?: 0.0
                    val ticks = ChartAxis.ticks(maxAbs)
                    val top = ticks.last()
                    Row(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.width(38.dp).height(100.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.End
                        ) {
                            ticks.reversed().forEach {
                                Text(ChartAxis.label(it), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Row(
                                Modifier.fillMaxWidth().height(100.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                series.forEach { day ->
                                    val h = if (top > 0) (abs(day.net) / top * 100).toInt().dp else 0.dp
                                    Box(
                                        Modifier
                                            .width(20.dp)
                                            .height(h)
                                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                            .background(if (day.net >= 0) scheme.primary else scheme.error)
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                series.forEach { day ->
                                    Text(
                                        day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                                        Modifier.width(20.dp),
                                        textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "dash-recent") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Recent activity", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onViewAll) { Text("View all") }
            }
        }
        if (periodRows.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                    Text("No transactions in this period", color = scheme.onSurfaceVariant)
                }
            }
        } else {
            val recent = periodRows.sortedByDescending { it.timestamp }.take(10)
            items(recent.size, key = { recent[it].id }) { index ->
                val row = recent[index]
                GlowCard(Modifier.fillMaxWidth(), glow = scheme.surfaceVariant) {
                    TxRow(row, row.code in codes, zone)
                }
            }
        }
    }
}
