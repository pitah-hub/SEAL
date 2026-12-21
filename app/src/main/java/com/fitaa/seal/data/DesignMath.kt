package com.fitaa.seal.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Y axis for the Daily profit chart. */
object ChartAxis {
    private val STEPS = doubleArrayOf(1.0, 2.0, 2.5, 5.0, 10.0)

    /** Ascending tick values starting at 0 and ending at or above maxValue. */
    fun ticks(maxValue: Double, intervals: Int = 4): List<Double> {
        if (!(maxValue > 0.0) || maxValue.isInfinite()) return listOf(0.0, 100.0)
        val raw = maxValue / intervals
        val magnitude = 10.0.pow(floor(log10(raw)))
        val step = STEPS.map { it * magnitude }.first { it >= raw - 1e-9 }
        val out = ArrayList<Double>()
        var i = 0
        while (true) {
            val v = step * i
            out.add(v)
            if (v >= maxValue - 1e-9) break
            i++
        }
        return out
    }

    private fun trim(x: Double): String {
        val s = String.format(Locale.US, "%.1f", x)
        return if (s.endsWith(".0")) s.dropLast(2) else s
    }

    fun label(v: Double): String {
        val a = abs(v)
        val sign = if (v < 0) "-" else ""
        return when {
            a >= 1_000_000.0 -> sign + trim(a / 1_000_000.0) + "M"
            a >= 10_000.0 -> sign + trim(a / 1_000.0) + "k"
            else -> sign + String.format(Locale.US, "%.0f", a)
        }
    }
}

/** Countdown text in the design: 0:42. */
object ClockFormat {
    fun format(ms: Long): String {
        val total = ceil(maxOf(0L, ms) / 1000.0).toLong()
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }
}

enum class TrendDirection { UP, DOWN, FLAT }

object NetTrend {
    /** Oldest first. Compares the newest value with the one before it. */
    fun of(values: List<Double>): TrendDirection {
        if (values.size < 2) return TrendDirection.FLAT
        val d = values.last() - values[values.size - 2]
        return when {
            d > 0.005 -> TrendDirection.UP
            d < -0.005 -> TrendDirection.DOWN
            else -> TrendDirection.FLAT
        }
    }
}

/** Short money and date text for tiles and lists. */
object DesignText {
    /** "KSh 15,200" for tiles. Whole shillings only. */
    fun tileMoney(x: Double): String {
        val r = Math.round(abs(x))
        val body = String.format(Locale.US, "%,d", r)
        return if (x < 0 && r > 0) "-KSh $body" else "KSh $body"
    }

    fun perMonth(x: Double): String = tileMoney(x) + " / mo (est)"

    fun shortDate(ms: Long, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH).format(Instant.ofEpochMilli(ms).atZone(zone))

    fun dateLabel(ms: Long, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("d MMM, yyyy", Locale.ENGLISH).format(Instant.ofEpochMilli(ms).atZone(zone))
}
