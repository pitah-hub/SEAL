package com.fitaa.seal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.Allocation
import com.fitaa.seal.data.AllocationProjected
import com.fitaa.seal.data.AllocationTotals
import com.fitaa.seal.data.ClockFormat
import com.fitaa.seal.data.DesignText
import com.fitaa.seal.data.FrictionDecision
import com.fitaa.seal.data.FrictionPolicy
import com.fitaa.seal.data.RuleChange
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** One compact slider card. Two of them sit side by side on the Rules tab. */
@Composable
fun PercentSliderCard(
    title: String,
    percent: Int,
    monthly: Double,
    accent: Color,
    enabled: Boolean,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    GlowCard(modifier, glow = accent) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text("$percent%", style = MaterialTheme.typography.headlineMedium)
            Slider(
                value = percent.toFloat(),
                onValueChange = { onChange(it.roundToInt()) },
                valueRange = 0f..100f,
                enabled = enabled,
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
            Text(DesignText.perMonth(monthly), style = MaterialTheme.typography.bodySmall, color = accent)
        }
    }
}

@Composable
fun ProjectedBalancesCard(totals: AllocationTotals, projected: AllocationProjected) {
    val scheme = MaterialTheme.colorScheme
    val whole = maxOf(projected.savings, 0.0) + maxOf(projected.reinvested, 0.0) + maxOf(projected.freeCash, 0.0)
    GlowCard(Modifier.fillMaxWidth(), glow = scheme.tertiary) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Projected balances", style = MaterialTheme.typography.titleMedium)
            Text(
                "Where each pot lands after one more month at your last 30 days. An estimate, not a promise.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Total saved", projected.savings, scheme.primary, Allocation.share(projected.savings, whole), Modifier.weight(1f))
                StatTile("Total reinvested", projected.reinvested, scheme.secondary, Allocation.share(projected.reinvested, whole), Modifier.weight(1f))
                StatTile("Free cash", projected.freeCash, scheme.tertiary, Allocation.share(projected.freeCash, whole), Modifier.weight(1f))
            }
            Text(
                "Now: saved ${DesignText.tileMoney(totals.saved)}, reinvested ${DesignText.tileMoney(totals.reinvested)}, " +
                    "free cash ${DesignText.tileMoney(totals.freeCash)}",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
        }
    }
}

/** The friction lock: reason, countdown chip, Confirm change (disabled until the wait is over), Cancel. */
@Composable
fun FrictionLockCard(
    decision: FrictionDecision,
    pending: RuleChange?,
    coolOffMs: Long,
    reason: String,
    message: String?,
    onReason: (String) -> Unit,
    onApply: () -> Unit,
    onRequest: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    GlowCard(Modifier.fillMaxWidth(), glow = scheme.secondary) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(scheme.primary.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) { NavIcon(NavIconKind.RULES, scheme.primary, Modifier.size(26.dp)) }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Friction lock", style = MaterialTheme.typography.titleMedium)
                    Text("to prevent quick changes", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
            if (pending != null) {
                PendingBlock(pending, onConfirm, onCancel)
            } else {
                when (decision) {
                    FrictionDecision.RequiresWait -> {
                        Text(
                            "You are lowering a percentage. Write why, then wait ${FrictionPolicy.formatRemaining(coolOffMs)} before it applies.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = reason,
                            onValueChange = onReason,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Type reason for changing rates...") },
                            supportingText = { Text("${reason.trim().length}/${FrictionPolicy.MIN_REASON_CHARS} characters") },
                            minLines = 2
                        )
                        GradientButton(
                            "Start the wait", onRequest, Modifier.fillMaxWidth(),
                            enabled = FrictionPolicy.reasonOk(reason)
                        )
                    }
                    FrictionDecision.ApplyNow -> {
                        Text("Raising applies straight away.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        GradientButton("Apply new percentages", onApply, Modifier.fillMaxWidth())
                    }
                    FrictionDecision.NoChange -> {
                        Text(
                            "Raising a percentage applies at once. Lowering needs a written reason and a wait of ${FrictionPolicy.formatRemaining(coolOffMs)}. Move a slider to begin.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant
                        )
                        GradientButton("Confirm change", {}, Modifier.fillMaxWidth(), enabled = false)
                    }
                    is FrictionDecision.Invalid -> Text(decision.reason, style = MaterialTheme.typography.bodyMedium, color = scheme.error)
                }
            }
            if (message != null) {
                Text(message, style = MaterialTheme.typography.bodySmall, color = scheme.error)
            }
        }
    }
}

@Composable
private fun PendingBlock(change: RuleChange, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var now by remember(change.id) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(change.id) {
        while (true) {
            now = System.currentTimeMillis()
            if (now >= change.effectiveAt) break
            delay(1000)
        }
    }
    val ready = FrictionPolicy.canConfirm(change.effectiveAt, now)
    Text(
        "Waiting to change Savings ${change.oldSavings}% to ${change.newSavings}% and Reinvestment ${change.oldReinvest}% to ${change.newReinvest}%.",
        style = MaterialTheme.typography.bodyMedium
    )
    Text(
        "Your reason: \"${change.reason}\"",
        style = MaterialTheme.typography.bodySmall,
        color = scheme.onSurfaceVariant
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (ready) {
            StatusChip("Ready", scheme.tertiary)
        } else {
            StatusChip("Waiting " + ClockFormat.format(FrictionPolicy.remainingMillis(change.effectiveAt, now)), AmberWarn)
        }
        GradientButton("Confirm change", onConfirm, Modifier.weight(1f), enabled = ready)
    }
    TextButton(onClick = onCancel) { Text("Cancel") }
}
