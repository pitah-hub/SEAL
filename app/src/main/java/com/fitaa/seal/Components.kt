package com.fitaa.seal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.fitaa.seal.data.NetWorthKind

/** Card with the soft glowing edge from the design. */
@Composable
fun GlowCard(
    modifier: Modifier = Modifier,
    glow: Color = MaterialTheme.colorScheme.primary,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(listOf(glow.copy(alpha = 0.75f), MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)))
        ),
        content = content
    )
}

/** A chip: filled outline when selected. Used for periods, filters and the Till/Personal/Combined switch. */
@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface)
            .border(1.dp, if (selected) accent else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            maxLines = 1,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** A small coloured tag such as INCOME or ESSENTIAL. */
@Composable
fun TagChip(text: String, color: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.22f))
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) { Text(text, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1) }
}

fun categoryColor(label: String, scheme: androidx.compose.material3.ColorScheme): Color = when (label) {
    "INCOME" -> scheme.tertiary
    "ESSENTIAL" -> scheme.primary
    "DEBT" -> scheme.secondary
    "FUN" -> Color(0xFFF59E0B)
    else -> scheme.onSurfaceVariant
}

/** A round badge holding a glyph or emoji. */
@Composable
fun IconBubble(glyph: String, tint: Color, modifier: Modifier = Modifier.size(44.dp)) {
    Box(
        modifier.clip(CircleShape).background(tint.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center
    ) { Text(glyph, style = MaterialTheme.typography.titleMedium, color = tint) }
}

fun kindEmoji(kind: NetWorthKind): String = when (kind) {
    NetWorthKind.MPESA_WALLET -> "\uD83D\uDC5B"
    NetWorthKind.TILL_FLOAT -> "\uD83C\uDFEA"
    NetWorthKind.CASH -> "\uD83D\uDCB5"
    NetWorthKind.BANK -> "\uD83C\uDFE6"
    NetWorthKind.SAVINGS -> "\uD83D\uDC37"
    NetWorthKind.CRYPTO -> "\u20BF"
    NetWorthKind.STOCKS -> "\uD83D\uDCC8"
    NetWorthKind.OWED_TO_ME -> "\uD83D\uDC65"
    NetWorthKind.AIRTIME -> "\uD83D\uDCF1"
    NetWorthKind.OTHER_ASSET -> "\u2B50"
    NetWorthKind.FULIZA -> "\uD83D\uDCB3"
    NetWorthKind.LOAN -> "\uD83C\uDFE6"
    NetWorthKind.BILLS -> "\uD83E\uDDFE"
    NetWorthKind.OWED_BY_ME -> "\uD83D\uDC64"
    NetWorthKind.OTHER_LIABILITY -> "\u2757"
}

enum class NavIconKind { DASHBOARD, ACTIVITY, RULES, ASSETS }

/** Line icons for the bottom bar, drawn in code (no icon library, so the build stays light). */
@Composable
fun NavIcon(kind: NavIconKind, tint: Color, modifier: Modifier = Modifier.size(24.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (kind) {
            NavIconKind.DASHBOARD -> {
                val s = w * 0.38f
                val gap = w * 0.08f
                for (i in 0..1) for (j in 0..1) {
                    drawRoundRect(
                        tint,
                        Offset(w * 0.08f + i * (s + gap), h * 0.08f + j * (s + gap)),
                        Size(s, s),
                        CornerRadius(w * 0.08f),
                        style = stroke
                    )
                }
            }
            NavIconKind.ACTIVITY -> {
                val p = Path().apply {
                    moveTo(w * 0.05f, h * 0.55f)
                    lineTo(w * 0.30f, h * 0.55f)
                    lineTo(w * 0.42f, h * 0.20f)
                    lineTo(w * 0.60f, h * 0.85f)
                    lineTo(w * 0.72f, h * 0.50f)
                    lineTo(w * 0.95f, h * 0.50f)
                }
                drawPath(p, tint, style = stroke)
            }
            NavIconKind.RULES -> {
                val shield = Path().apply {
                    moveTo(w * 0.50f, h * 0.08f)
                    lineTo(w * 0.85f, h * 0.22f)
                    lineTo(w * 0.85f, h * 0.52f)
                    lineTo(w * 0.50f, h * 0.92f)
                    lineTo(w * 0.15f, h * 0.52f)
                    lineTo(w * 0.15f, h * 0.22f)
                    close()
                }
                drawPath(shield, tint, style = stroke)
                val tick = Path().apply {
                    moveTo(w * 0.34f, h * 0.48f)
                    lineTo(w * 0.46f, h * 0.60f)
                    lineTo(w * 0.68f, h * 0.36f)
                }
                drawPath(tick, tint, style = stroke)
            }
            NavIconKind.ASSETS -> {
                drawRoundRect(tint, Offset(w * 0.08f, h * 0.22f), Size(w * 0.84f, h * 0.60f), CornerRadius(w * 0.10f), style = stroke)
                drawCircle(tint, w * 0.06f, Offset(w * 0.74f, h * 0.52f))
            }
        }
    }
}

/** Inbox tray, used by the Unparsed badge. */
@Composable
fun InboxIcon(tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val tray = Path().apply {
            moveTo(w * 0.10f, h * 0.55f)
            lineTo(w * 0.25f, h * 0.15f)
            lineTo(w * 0.75f, h * 0.15f)
            lineTo(w * 0.90f, h * 0.55f)
            lineTo(w * 0.90f, h * 0.85f)
            lineTo(w * 0.10f, h * 0.85f)
            close()
        }
        drawPath(tray, tint, style = stroke)
        val lip = Path().apply {
            moveTo(w * 0.10f, h * 0.55f)
            lineTo(w * 0.35f, h * 0.55f)
            lineTo(w * 0.40f, h * 0.68f)
            lineTo(w * 0.60f, h * 0.68f)
            lineTo(w * 0.65f, h * 0.55f)
            lineTo(w * 0.90f, h * 0.55f)
        }
        drawPath(lip, tint, style = stroke)
    }
}

/** Backspace key glyph for the PIN pad. */
@Composable
fun BackspaceIcon(tint: Color, modifier: Modifier = Modifier.size(26.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val shape = Path().apply {
            moveTo(w * 0.30f, h * 0.20f)
            lineTo(w * 0.92f, h * 0.20f)
            lineTo(w * 0.92f, h * 0.80f)
            lineTo(w * 0.30f, h * 0.80f)
            lineTo(w * 0.06f, h * 0.50f)
            close()
        }
        drawPath(shape, tint, style = stroke)
        drawLine(tint, Offset(w * 0.50f, h * 0.38f), Offset(w * 0.74f, h * 0.62f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.74f, h * 0.38f), Offset(w * 0.50f, h * 0.62f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
    }
}

/** A tiny trend line. Needs at least two points. */
@Composable
fun Sparkline(values: List<Double>, color: Color, modifier: Modifier = Modifier.size(width = 120.dp, height = 56.dp)) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val lo = values.min()
        val hi = values.max()
        val span = if (hi - lo < 1e-9) 1.0 else hi - lo
        val stepX = size.width / (values.size - 1)
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = stepX * i
            val y = (size.height * (1.0 - (v - lo) / span)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val lastY = (size.height * (1.0 - (values.last() - lo) / span)).toFloat()
        drawCircle(color, 7f, Offset(size.width, lastY))
    }
}

@Composable
fun ScreenHeader(title: String, trailing: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SealLogo(Modifier.size(40.dp))
        Text(
            title,
            modifier = Modifier.padding(start = 10.dp).weight(1f),
            style = MaterialTheme.typography.headlineSmall
        )
        trailing()
    }
}
