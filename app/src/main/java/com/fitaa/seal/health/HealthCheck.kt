package com.fitaa.seal.health

import com.fitaa.seal.data.Transaction
import com.fitaa.seal.data.TransactionType
import com.fitaa.seal.data.TxSource
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ExitRecord(val timestamp: Long, val reason: Int)

/** Decides when the "Seal was stopped" card shows and what it says. Pure. */
object HealthCheck {
    const val WINDOW_DAYS = 7
    const val DAY_MS = 86_400_000L

    /** A row saved this long after its SMS arrived was recovered by a rescan. */
    const val LATE_MS = 5 * 60_000L

    // ApplicationExitInfo reason codes
    const val REASON_LOW_MEMORY = 3
    const val REASON_EXCESSIVE_RESOURCE_USAGE = 9
    const val REASON_USER_REQUESTED = 10   // force stop, and on some phones a swipe-away
    const val REASON_USER_STOPPED = 11

    /** Remove 10 here if swipe-away turns out to trigger the card on your phone. */
    val BAD_REASONS = setOf(
        REASON_LOW_MEMORY,
        REASON_EXCESSIVE_RESOURCE_USAGE,
        REASON_USER_REQUESTED,
        REASON_USER_STOPPED
    )
    private val STOPPED_BY_PHONE = setOf(REASON_LOW_MEMORY, REASON_EXCESSIVE_RESOURCE_USAGE)

    /** The newest bad exit in the last 7 days that the owner has not dismissed yet. */
    fun pending(exits: List<ExitRecord>, now: Long, lastShownAt: Long): ExitRecord? =
        exits
            .filter { it.reason in BAD_REASONS && it.timestamp >= now - WINDOW_DAYS * DAY_MS && it.timestamp > lastShownAt }
            .maxByOrNull { it.timestamp }

    /** Till payments that reached the phone after the exit but were only saved later, by a rescan. */
    fun recoveredCount(rows: List<Transaction>, exitAt: Long): Int =
        rows.count {
            it.type == TransactionType.TILL_RECEIVED &&
                it.source == TxSource.SMS &&
                it.timestamp >= exitAt &&
                it.savedAt > 0L &&
                it.savedAt - it.timestamp > LATE_MS
        }

    fun message(exit: ExitRecord, recovered: Int, now: Long, zone: ZoneId): String {
        val at = Instant.ofEpochMilli(exit.timestamp).atZone(zone)
        val sameDay = at.toLocalDate() == Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val whenText = DateTimeFormatter.ofPattern(if (sameDay) "HH:mm" else "EEE d MMM HH:mm", Locale.ENGLISH).format(at)
        val who = if (exit.reason in STOPPED_BY_PHONE) "Seal was stopped by the phone" else "Seal was force-stopped or closed"
        val tail = when (recovered) {
            0 -> "No payments needed recovering."
            1 -> "1 payment was recovered from your inbox."
            else -> "$recovered payments were recovered from your inbox."
        }
        return "$who at $whenText. $tail"
    }
}
