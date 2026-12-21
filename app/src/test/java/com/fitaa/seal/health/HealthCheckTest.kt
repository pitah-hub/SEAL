package com.fitaa.seal.health

import com.fitaa.seal.data.Transaction
import com.fitaa.seal.data.TransactionType
import com.fitaa.seal.data.TxSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class HealthCheckTest {
    private val day = HealthCheck.DAY_MS
    private val now = 100 * day
    private val zone = ZoneId.of("Africa/Nairobi")

    private fun exit(ageMs: Long, reason: Int) = ExitRecord(now - ageMs, reason)

    private fun tx(
        timestamp: Long,
        savedAt: Long,
        type: TransactionType = TransactionType.TILL_RECEIVED,
        source: TxSource = TxSource.SMS
    ) = Transaction(
        profileId = 1, code = "C$timestamp", type = type, amount = 10.0,
        date = "1/1/26", time = "1:00 PM", rawMessage = "", timestamp = timestamp,
        source = source, savedAt = savedAt
    )

    @Test fun picksTheNewestBadExit() {
        val exits = listOf(exit(3 * day, 10), exit(1 * day, 3), exit(2 * day, 11))
        assertEquals(now - 1 * day, HealthCheck.pending(exits, now, 0L)?.timestamp)
    }

    @Test fun ignoresHarmlessReasons() {
        val exits = listOf(exit(day, 1), exit(day, 4), exit(day, 16))
        assertNull(HealthCheck.pending(exits, now, 0L))
    }

    @Test fun ignoresExitsOlderThanSevenDays() {
        assertNull(HealthCheck.pending(listOf(exit(8 * day, 3)), now, 0L))
    }

    @Test fun ignoresAnExitThatWasAlreadyDismissed() {
        val e = exit(day, 3)
        assertNull(HealthCheck.pending(listOf(e), now, e.timestamp))
        assertEquals(e, HealthCheck.pending(listOf(e), now, e.timestamp - 1))
    }

    @Test fun aNewerExitShowsAfterAnOlderOneWasDismissed() {
        val older = exit(3 * day, 3)
        val newer = exit(1 * day, 10)
        assertEquals(newer, HealthCheck.pending(listOf(older, newer), now, older.timestamp))
    }

    @Test fun noExitsGivesNull() {
        assertNull(HealthCheck.pending(emptyList(), now, 0L))
    }

    @Test fun lateRowsAreRecoveredAndLiveRowsAreNot() {
        val exitAt = 1_000_000L
        val rows = listOf(
            tx(timestamp = exitAt + 10_000, savedAt = exitAt + 3_600_000),   // saved an hour later: recovered
            tx(timestamp = exitAt + 20_000, savedAt = exitAt + 25_000),      // saved 5 s later: live
            tx(timestamp = exitAt + 30_000, savedAt = exitAt + 30_000 + HealthCheck.LATE_MS) // exactly 5 min: not late enough
        )
        assertEquals(1, HealthCheck.recoveredCount(rows, exitAt))
    }

    @Test fun rowsBeforeTheExitAreNotCounted() {
        val exitAt = 1_000_000L
        assertEquals(0, HealthCheck.recoveredCount(listOf(tx(exitAt - 1, exitAt + 9_999_999)), exitAt))
    }

    @Test fun oldRowsWithoutSavedAtAreNotCounted() {
        val exitAt = 1_000_000L
        assertEquals(0, HealthCheck.recoveredCount(listOf(tx(exitAt + 5, 0L)), exitAt))
    }

    @Test fun otherTypesAndManualRowsAreNotCounted() {
        val exitAt = 1_000_000L
        val late = exitAt + 9_999_999
        val rows = listOf(
            tx(exitAt + 5, late, type = TransactionType.PERSONAL_RECEIVED),
            tx(exitAt + 6, late, source = TxSource.MANUAL)
        )
        assertEquals(0, HealthCheck.recoveredCount(rows, exitAt))
    }

    private fun at(day: Int, hour: Int, minute: Int) =
        ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Test fun messageForAPhoneStopOnTheSameDay() {
        val msg = HealthCheck.message(ExitRecord(at(15, 19, 14), 3), 3, at(15, 21, 0), zone)
        assertEquals("Seal was stopped by the phone at 19:14. 3 payments were recovered from your inbox.", msg)
    }

    @Test fun messageForAForceStopOnAnEarlierDay() {
        val msg = HealthCheck.message(ExitRecord(at(14, 19, 14), 10), 1, at(15, 10, 0), zone)
        assertEquals("Seal was force-stopped or closed at Mon 14 Dec 19:14. 1 payment was recovered from your inbox.", msg)
    }

    @Test fun messageWhenNothingNeededRecovering() {
        val msg = HealthCheck.message(ExitRecord(at(15, 8, 5), 11), 0, at(15, 9, 0), zone)
        assertEquals("Seal was force-stopped or closed at 08:05. No payments needed recovering.", msg)
    }
}
