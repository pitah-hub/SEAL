package com.fitaa.seal.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DesignMathTest {
    private val delta = 0.0001
    private val zone = ZoneId.of("Africa/Nairobi")

    @Test fun ticksMatchTheDesignExample() {
        assertEquals(listOf(0.0, 2000.0, 4000.0, 6000.0, 8000.0), ChartAxis.ticks(7000.0))
        assertEquals(listOf(0.0, 2000.0, 4000.0, 6000.0, 8000.0), ChartAxis.ticks(8000.0))
    }

    @Test fun ticksUseNiceSteps() {
        assertEquals(listOf(0.0, 25.0, 50.0, 75.0, 100.0), ChartAxis.ticks(100.0))
        assertEquals(listOf(0.0, 500.0, 1000.0, 1500.0), ChartAxis.ticks(1234.0))
    }

    @Test fun noDataGivesADefaultAxis() {
        assertEquals(listOf(0.0, 100.0), ChartAxis.ticks(0.0))
        assertEquals(listOf(0.0, 100.0), ChartAxis.ticks(-5.0))
        assertEquals(listOf(0.0, 100.0), ChartAxis.ticks(Double.NaN))
    }

    @Test fun ticksAlwaysStartAtZeroClimbAndCoverTheMax() {
        for (m in listOf(0.5, 3.0, 99.0, 250.0, 999.0, 4000.0, 12_345.0, 87_000.0, 1_200_000.0)) {
            val t = ChartAxis.ticks(m)
            assertEquals(0.0, t.first(), delta)
            assertTrue("max $m ticks $t", t.last() >= m - 1e-6)
            for (i in 1 until t.size) assertTrue(t[i] > t[i - 1])
        }
    }

    @Test fun axisLabelsAreShort() {
        assertEquals("0", ChartAxis.label(0.0))
        assertEquals("25", ChartAxis.label(25.0))
        assertEquals("2000", ChartAxis.label(2000.0))
        assertEquals("12k", ChartAxis.label(12_000.0))
        assertEquals("12.5k", ChartAxis.label(12_500.0))
        assertEquals("1.5M", ChartAxis.label(1_500_000.0))
        assertEquals("-2000", ChartAxis.label(-2000.0))
    }

    @Test fun clockShowsMinutesAndSeconds() {
        assertEquals("0:42", ClockFormat.format(42_000L))
        assertEquals("0:42", ClockFormat.format(41_001L))
        assertEquals("0:00", ClockFormat.format(0L))
        assertEquals("0:00", ClockFormat.format(-5L))
        assertEquals("1:30", ClockFormat.format(90_000L))
        assertEquals("1:01:01", ClockFormat.format(3_661_000L))
        assertEquals("24:00:00", ClockFormat.format(86_400_000L))
    }

    @Test fun trendComparesTheNewestTwoValues() {
        assertEquals(TrendDirection.FLAT, NetTrend.of(emptyList()))
        assertEquals(TrendDirection.FLAT, NetTrend.of(listOf(5.0)))
        assertEquals(TrendDirection.UP, NetTrend.of(listOf(10.0, 20.0)))
        assertEquals(TrendDirection.DOWN, NetTrend.of(listOf(20.0, 10.0)))
        assertEquals(TrendDirection.FLAT, NetTrend.of(listOf(10.0, 10.001)))
        assertEquals(TrendDirection.UP, NetTrend.of(listOf(100.0, 5.0, 6.0)))
    }

    @Test fun tileMoneyIsWholeShillings() {
        assertEquals("KSh 15,200", DesignText.tileMoney(15_200.0))
        assertEquals("KSh 40,050", DesignText.tileMoney(40_050.4))
        assertEquals("KSh 0", DesignText.tileMoney(0.4))
        assertEquals("-KSh 400", DesignText.tileMoney(-400.0))
        assertEquals("KSh 0", DesignText.tileMoney(-0.2))
    }

    @Test fun perMonthText() {
        assertEquals("KSh 12,862 / mo (est)", DesignText.perMonth(12_862.0))
    }

    @Test fun dateLabels() {
        val ms = ZonedDateTime.of(2026, 12, 13, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("13 Dec", DesignText.shortDate(ms, zone))
        assertEquals("13 Dec, 2026", DesignText.dateLabel(ms, zone))
    }
}
