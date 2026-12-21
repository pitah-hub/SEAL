package com.fitaa.seal.sms

/** First scan reads everything. Later scans only look back to the last scan minus a safety overlap. */
object ScanWindow {
    private const val OVERLAP_MS = 2L * 24 * 60 * 60 * 1000

    fun sinceMillis(lastScanAt: Long, fullRescan: Boolean): Long =
        if (fullRescan || lastScanAt <= 0L) 0L else maxOf(0L, lastScanAt - OVERLAP_MS)
}
