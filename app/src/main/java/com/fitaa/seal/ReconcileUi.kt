package com.fitaa.seal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.BalanceState
import com.fitaa.seal.data.BalanceStatus
import com.fitaa.seal.data.DailyTotals
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ReconcileBadge(status: BalanceStatus, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val tint = when (status.state) {
        BalanceState.RECONCILED -> scheme.tertiary
        BalanceState.MISMATCH -> scheme.error
        BalanceState.NO_DATA -> scheme.onSurfaceVariant
    }
    val prefix = when (status.state) {
        BalanceState.RECONCILED -> "\u2713 "
        BalanceState.MISMATCH -> "! "
        BalanceState.NO_DATA -> ""
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.22f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(prefix + status.label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
fun GapDialog(status: BalanceStatus, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val zone = ZoneId.systemDefault()
    val fmt = remember { DateTimeFormatter.ofPattern("EEE d MMM HH:mm", Locale.ENGLISH) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Till balance check") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (status.state) {
                    BalanceState.NO_DATA -> Text("No till payments with a balance in the last 7 days, so there is nothing to check yet.")
                    BalanceState.RECONCILED -> Text("Every till balance in the last 7 days matches the payments Seal read (${status.checked} checks).")
                    BalanceState.MISMATCH -> {
                        Text(
                            "Each till text carries the balance after it. These did not add up to the previous balance plus the payment. Either a message was missed, or money left the till. Withdrawals and sends from the till are not read yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                        status.gaps.take(20).forEach { g ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(fmt.format(Instant.ofEpochMilli(g.timestamp).atZone(zone)), style = MaterialTheme.typography.labelMedium)
                                Text(
                                    "${g.code}: balance was ${DailyTotals.ksh(g.actual)}, expected ${DailyTotals.ksh(g.expected)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    if (g.difference < 0) "${DailyTotals.ksh(-g.difference)} less than expected"
                                    else "${DailyTotals.ksh(g.difference)} more than expected",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.error
                                )
                            }
                        }
                        if (status.gaps.size > 20) {
                            Text("and ${status.gaps.size - 20} more", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    )
}
