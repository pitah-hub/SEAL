package com.fitaa.seal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.Allocation
import com.fitaa.seal.data.AllocationUi
import com.fitaa.seal.data.DailyTotals
import kotlin.math.abs

@Composable
fun AllocationDashboardCard(ui: AllocationUi, onConfirm: () -> Unit) {
    val till = ui.till ?: return
    val scheme = MaterialTheme.colorScheme
    val suggested = Allocation.suggestedForDay(ui.todayProfit, till.savingsPercent, till.reinvestPercent)
    val done = ui.todaySetAside
    GlowCard(Modifier.fillMaxWidth(), glow = scheme.tertiary) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Allocation & discipline", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Total saved", ui.totals.saved, scheme.primary, Allocation.share(ui.totals.saved, ui.allTimeProfit), Modifier.weight(1f))
                StatTile("Total reinvested", ui.totals.reinvested, scheme.secondary, Allocation.share(ui.totals.reinvested, ui.allTimeProfit), Modifier.weight(1f))
                StatTile("Free cash", ui.totals.freeCash, scheme.tertiary, Allocation.share(ui.totals.freeCash, ui.allTimeProfit), Modifier.weight(1f))
            }
            when {
                till.savingsPercent + till.reinvestPercent == 0 -> Text(
                    "Set your savings and reinvestment percentages on the Rules tab, then confirm each day here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                done != null -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NavIcon(NavIconKind.RULES, scheme.tertiary, Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Set aside today", style = MaterialTheme.typography.titleSmall, color = scheme.tertiary)
                            Text(
                                "Saved ${DailyTotals.ksh(done.saved)}, reinvested ${DailyTotals.ksh(done.reinvested)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                    val changed = abs(done.saved - suggested.saved) >= 0.01 || abs(done.reinvested - suggested.reinvested) >= 0.01
                    if (changed) {
                        TextButton(onClick = onConfirm) { Text("Update amounts to ${DailyTotals.ksh(suggested.total)}") }
                    }
                }
                suggested.total <= 0.0 -> Text(
                    "No profit to set aside yet today.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                else -> {
                    Text(
                        "Suggested today: save ${DailyTotals.ksh(suggested.saved)}, reinvest ${DailyTotals.ksh(suggested.reinvested)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    GradientButton(
                        text = "Confirm set-aside",
                        onClick = onConfirm,
                        modifier = Modifier.fillMaxWidth(),
                        leading = { NavIcon(NavIconKind.RULES, scheme.onPrimary, Modifier.size(18.dp)) }
                    )
                    Text(
                        "Seal records this. You move the money yourself.",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
