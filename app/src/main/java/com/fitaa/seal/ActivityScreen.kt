package com.fitaa.seal

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.data.CashFlow
import com.fitaa.seal.data.Category
import com.fitaa.seal.data.DailyTotals
import com.fitaa.seal.data.DatabaseProvider
import com.fitaa.seal.data.FlowScope
import com.fitaa.seal.data.PayeeRule
import com.fitaa.seal.data.Period
import com.fitaa.seal.data.Periods
import com.fitaa.seal.data.Transaction
import com.fitaa.seal.data.TxDescribe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class LedgerFilter(val label: String) {
    ALL("All"), IN("Money in"), OUT("Money out"), UNTAGGED("Untagged")
}

/** One ledger line. Shared by the Dashboard preview and the Activity list. */
@Composable
fun TxRow(t: Transaction, ownTransfer: Boolean, zone: ZoneId) {
    val scheme = MaterialTheme.colorScheme
    val direction = CashFlow.direction(t.type)
    val tint = when {
        ownTransfer -> scheme.onSurfaceVariant
        direction == CashFlow.Direction.IN -> scheme.tertiary
        direction == CashFlow.Direction.OUT -> scheme.secondary
        else -> scheme.onSurfaceVariant
    }
    val glyph = when {
        ownTransfer || direction == CashFlow.Direction.NEUTRAL -> "\u21C4"
        direction == CashFlow.Direction.IN -> "\u2193"
        else -> "\u2191"
    }
    val whenText = if (t.timestamp > 0) {
        Instant.ofEpochMilli(t.timestamp).atZone(zone).format(DateTimeFormatter.ofPattern("d MMM, h:mm a"))
    } else listOf(t.date, t.time).filter { it.isNotBlank() }.joinToString(" ")
    val sign = when (direction) {
        CashFlow.Direction.IN -> "+"
        CashFlow.Direction.OUT -> "-"
        CashFlow.Direction.NEUTRAL -> ""
    }

    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBubble(glyph, tint)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (ownTransfer) "own transfer, not counted" else TxDescribe.title(t),
                style = MaterialTheme.typography.bodyLarge,
                color = if (ownTransfer) scheme.onSurfaceVariant else scheme.onSurface,
                maxLines = 1
            )
            val from = TxDescribe.fromLine(t)
            if (from.isNotEmpty() && !ownTransfer) {
                Text(from, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
            }
            Text(
                listOf(t.code.takeIf { !it.startsWith("MANUAL-") }, whenText).filterNotNull().filter { it.isNotBlank() }.joinToString("  \u2022  "),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                if (ownTransfer) "\u2013" else sign + DailyTotals.ksh(t.amount),
                style = MaterialTheme.typography.titleMedium,
                color = tint
            )
            if (!ownTransfer && direction != CashFlow.Direction.NEUTRAL) {
                val label = TxDescribe.categoryLabel(t)
                TagChip(label, categoryColor(label, scheme))
            }
        }
    }
}

@Composable
fun ActivityScreen() {
    val ctx = LocalContext.current.applicationContext
    val uiScope = rememberCoroutineScope()
    val db by produceState<AppDatabase?>(initialValue = null) { value = DatabaseProvider.get(ctx) }
    val database = db
    var filter by remember { mutableStateOf(LedgerFilter.ALL) }

    if (database == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Loading...") }
        return
    }

    val scheme = MaterialTheme.colorScheme
    val zone = ZoneId.systemDefault()
    val range = remember { Periods.range(Period.LAST_30_DAYS, LocalDate.now(), zone) }
    val rows by remember(range) {
        database.reportDao().observeAllBetween(range.first, range.second)
    }.collectAsState(initial = emptyList())
    val profiles by remember(database) { database.profileDao().observeAll() }.collectAsState(initial = emptyList())
    val transferCodes by remember(database) {
        database.reportDao().observeTransferCodes()
    }.collectAsState(initial = emptyList())

    val types = profiles.associate { it.id to it.type }
    val codes = transferCodes.toSet()
    val payees = CashFlow.untaggedPayees(rows, types, codes, FlowScope.COMBINED, 3)
    val shown = rows.filter {
        val dir = CashFlow.direction(it.type)
        when (filter) {
            LedgerFilter.ALL -> true
            LedgerFilter.IN -> dir == CashFlow.Direction.IN
            LedgerFilter.OUT -> dir == CashFlow.Direction.OUT
            LedgerFilter.UNTAGGED -> dir == CashFlow.Direction.OUT &&
                (it.category == null || it.category == Category.INCOME) && it.code !in codes
        }
    }.take(150)

    fun tag(key: String, category: Category) {
        uiScope.launch {
            withContext(Dispatchers.IO) {
                database.payeeRuleDao().upsert(PayeeRule(payeeKey = key, category = category))
                database.transactionDao().categoriseUntaggedPayee(key, category)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "act-header") { ScreenHeader("Activity") }
        item(key = "act-filters") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LedgerFilter.values().forEach { SolidPill(it.label, filter == it, { filter = it }) }
            }
        }
        if (payees.isNotEmpty()) {
            item(key = "act-tag") {
                GlowCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TagIcon(scheme.primary, Modifier.size(36.dp))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Tag your spending", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Tag a payee once and every payment to them is tagged",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant
                                )
                            }
                        }
                        payees.forEach { p ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "${p.name}  ${DailyTotals.ksh(p.total)}  (${p.count}x)",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CategoryButton("Essential", scheme.primary, scheme.onPrimary, { tag(p.key, Category.ESSENTIAL) })
                                    CategoryButton("Debt", scheme.secondary, Color.White, { tag(p.key, Category.DEBT_SERVICING) })
                                    CategoryButton("Fun", scheme.tertiary, scheme.onPrimary, { tag(p.key, Category.DISCRETIONARY) })
                                }
                            }
                        }
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            item(key = "act-empty") {
                Text(
                    "Nothing to show here yet.",
                    Modifier.fillMaxWidth().padding(24.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        items(shown, key = { "tx-${it.id}" }) { t ->
            GlowCard(Modifier.fillMaxWidth(), glow = scheme.surfaceVariant) {
                TxRow(t, t.code in codes, zone)
            }
        }
    }
}
