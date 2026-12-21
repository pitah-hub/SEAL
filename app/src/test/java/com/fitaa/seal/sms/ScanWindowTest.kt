package com.fitaa.seal.sms

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanWindowTest {
    private val day = 24L * 60 * 60 * 1000

    @Test fun firstScanReadsEverything() {
        assertEquals(0L, ScanWindow.sinceMillis(0L, false))
    }

    @Test fun laterScansLookBackTwoDaysBeforeTheLastScan() {
        val last = 100 * day
        assertEquals(98 * day, ScanWindow.sinceMillis(last, false))
    }

    @Test fun fullRescanAlwaysReadsEverything() {
        assertEquals(0L, ScanWindow.sinceMillis(100 * day, true))
    }

    @Test fun neverGoesNegative() {
        assertEquals(0L, ScanWindow.sinceMillis(day, false))
    }
}
