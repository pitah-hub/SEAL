package com.fitaa.seal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.DesignText
import com.fitaa.seal.data.TrendDirection

val AmberWarn = Color(0xFFF59E0B)
val AlertRed = Color(0xFFEF4444)
private val BlueAccent = Color(0xFF38BDF8)

/** Filled cyan-to-blue button from the design. */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    val fill: Modifier = if (enabled) {
        Modifier.background(Brush.horizontalGradient(listOf(scheme.primary, BlueAccent)), shape)
    } else {
        Modifier.background(scheme.surfaceVariant, shape)
    }
    Row(
        modifier
            .clip(shape)
            .then(fill)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) scheme.onPrimary else scheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

/** Period chip: solid cyan when selected. */
@Composable
fun SolidPill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) scheme.primary else scheme.surface)
            .border(1.dp, if (selected) scheme.primary else scheme.surfaceVariant, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            maxLines = 1,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant
        )
    }
}

/** Scope chip: outlined, with a green dot when selected and showDot is true. */
@Composable
fun DotPill(text: String, selected: Boolean, showDot: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) scheme.primary.copy(alpha = 0.18f) else scheme.surface)
            .border(1.dp, if (selected) scheme.primary else scheme.surfaceVariant, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected && showDot) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(scheme.tertiary))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            maxLines = 1,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) scheme.primary else scheme.onSurfaceVariant
        )
    }
}

/** Small outlined status chip, for example "Waiting 0:42". */
@Composable
fun StatusChip(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1) }
}

/** Red count bubble. Draws nothing for 0. */
@Composable
fun CountBadge(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    Box(
        modifier.clip(RoundedCornerShape(50)).background(AlertRed).padding(horizontal = 7.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (count > 999) "999+" else count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1
        )
    }
}

/** A tile with a label, a whole-shilling value and a thin progress bar. */
@Composable
fun StatTile(label: String, value: Double, accent: Color, fraction: Float, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .clip(shape)
            .background(scheme.surfaceVariant.copy(alpha = 0.55f))
            .border(1.dp, accent.copy(alpha = 0.35f), shape)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = accent, maxLines = 1)
        Text(
            DesignText.tileMoney(value),
            style = MaterialTheme.typography.titleSmall,
            color = if (value < 0) scheme.error else scheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(scheme.surface)) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0.04f, 1f))
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(accent)
            )
        }
    }
}

/** Coloured Essential / Debt / Fun button. */
@Composable
fun CategoryButton(
    label: String,
    color: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.9f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = contentColor, maxLines = 1) }
}

/** Mail icon with the red count, used in the Dashboard header. */
@Composable
fun UnparsedBell(count: Int, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            MailIcon(scheme.onSurface, Modifier.size(26.dp))
            CountBadge(count, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-4).dp))
        }
        Text("Unparsed", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
    }
}

/** Gear icon button for the header. */
@Composable
fun SettingsBell(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GearIcon(scheme.onSurface, Modifier.size(26.dp))
        Text("Settings", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
    }
}

@Composable
fun MailIcon(tint: Color, modifier: Modifier = Modifier.size(26.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(tint, Offset(w * 0.08f, h * 0.20f), Size(w * 0.84f, h * 0.60f), CornerRadius(w * 0.10f), style = stroke)
        val flap = Path().apply {
            moveTo(w * 0.12f, h * 0.28f)
            lineTo(w * 0.50f, h * 0.56f)
            lineTo(w * 0.88f, h * 0.28f)
        }
        drawPath(flap, tint, style = stroke)
    }
}

@Composable
fun FingerprintIcon(tint: Color, modifier: Modifier = Modifier.size(28.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.07f, cap = StrokeCap.Round)
        val cx = w / 2f
        val cy = h / 2f
        listOf(0.16f, 0.28f, 0.40f).forEach { r ->
            drawArc(
                tint, 200f, 140f, false,
                Offset(cx - w * r, cy - w * r), Size(w * r * 2f, w * r * 2f), style = stroke
            )
        }
        listOf(0.22f, 0.34f).forEach { r ->
            drawArc(
                tint, 20f, 140f, false,
                Offset(cx - w * r, cy - w * r), Size(w * r * 2f, w * r * 2f), style = stroke
            )
        }
        drawLine(tint, Offset(cx, cy - w * 0.04f), Offset(cx, cy + w * 0.12f), strokeWidth = w * 0.07f, cap = StrokeCap.Round)
    }
}

@Composable
fun InfoIcon(tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
        drawCircle(tint, radius = w * 0.42f, style = stroke)
        drawCircle(tint, w * 0.05f, Offset(w / 2f, h * 0.32f))
        drawLine(tint, Offset(w / 2f, h * 0.46f), Offset(w / 2f, h * 0.72f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
    }
}

@Composable
fun TagIcon(tint: Color, modifier: Modifier = Modifier.size(32.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            moveTo(w * 0.12f, h * 0.50f)
            lineTo(w * 0.50f, h * 0.12f)
            lineTo(w * 0.88f, h * 0.12f)
            lineTo(w * 0.88f, h * 0.12f)
            lineTo(w * 0.88f, h * 0.50f)
            lineTo(w * 0.50f, h * 0.88f)
            close()
        }
        drawPath(p, tint, style = stroke)
        drawCircle(tint, w * 0.06f, Offset(w * 0.70f, h * 0.30f))
    }
}

@Composable
fun ChevronIcon(tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            moveTo(w * 0.35f, h * 0.18f)
            lineTo(w * 0.68f, h * 0.50f)
            lineTo(w * 0.35f, h * 0.82f)
        }
        drawPath(p, tint, style = stroke)
    }
}

@Composable
fun TrendArrow(direction: TrendDirection, tint: Color, modifier: Modifier = Modifier.size(28.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (direction) {
            TrendDirection.FLAT -> {
                drawLine(tint, Offset(w * 0.10f, h * 0.50f), Offset(w * 0.90f, h * 0.50f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
                val head = Path().apply {
                    moveTo(w * 0.68f, h * 0.30f)
                    lineTo(w * 0.90f, h * 0.50f)
                    lineTo(w * 0.68f, h * 0.70f)
                }
                drawPath(head, tint, style = stroke)
            }
            else -> {
                val down = direction == TrendDirection.DOWN
                fun y(v: Float) = if (down) h * (1f - v) else h * v
                val line = Path().apply {
                    moveTo(w * 0.08f, y(0.72f))
                    lineTo(w * 0.38f, y(0.42f))
                    lineTo(w * 0.55f, y(0.58f))
                    lineTo(w * 0.90f, y(0.22f))
                }
                drawPath(line, tint, style = stroke)
                val head = Path().apply {
                    moveTo(w * 0.66f, y(0.20f))
                    lineTo(w * 0.90f, y(0.22f))
                    lineTo(w * 0.88f, y(0.46f))
                }
                drawPath(head, tint, style = stroke)
            }
        }
    }
}

@Composable
fun GearIcon(tint: Color, modifier: Modifier = Modifier.size(26.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawCircle(tint, radius = w * 0.20f, style = stroke)
        val path = Path()
        for (i in 0 until 8) {
            val angle = i * 45f * (Math.PI / 180f).toFloat()
            val x1 = (w / 2f + w * 0.28f * kotlin.math.cos(angle.toDouble()).toFloat())
            val y1 = (h / 2f + h * 0.28f * kotlin.math.sin(angle.toDouble()).toFloat())
            val x2 = (w / 2f + w * 0.42f * kotlin.math.cos(angle.toDouble()).toFloat())
            val y2 = (h / 2f + h * 0.42f * kotlin.math.sin(angle.toDouble()).toFloat())
            drawLine(tint, Offset(x1, y1), Offset(x2, y2), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
        }
    }
}
