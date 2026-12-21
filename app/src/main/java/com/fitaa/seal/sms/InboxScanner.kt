package com.fitaa.seal.sms

import android.content.Context
import android.provider.Telephony
import android.util.Log
import com.fitaa.seal.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ScanSummary(
    val sinceMillis: Long,         // 0 = from the beginning
    val read: Int,                 // messages read from the inbox
    val fromMpesa: Int,            // passed the sender gate
    val saved: Int,
    val duplicates: Int,
    val quarantined: Int,
    val alreadyQuarantined: Int,
    val loggedOnly: Int,           // recognised types that are not saved yet
    val waitingForProfile: Int,
    val failed: Int,
    val ignoredButLooksLikeMpesa: Int,   // gate said no, wording said yes: a sender is probably missing
    val suspectSenders: List<String>
)

/**
 * Reads the SMS inbox and pushes every message through the SAME path as a live SMS:
 * sender gate -> classify -> ingest. Safe to run on every app open because:
 *   - till payments are deduplicated by the unique (profileId, code) index
 *   - quarantine is deduplicated by message text
 * The first scan imports the whole inbox. After that only the recent window is read, so
 * opening the app stays fast. This is what recovers messages a killed app never saw.
 */
object InboxScanner {
    private const val TAG = "SealScan"
    private const val PREFS = "seal_scan"
    private const val K_LAST_SCAN = "last_scan_at"
    private const val SAFETY_CAP = 50_000

    private class Row(val sender: String?, val body: String, val date: Long)

    suspend fun scan(
        context: Context,
        db: AppDatabase,
        isDebug: Boolean,
        fullRescan: Boolean = false
    ): ScanSummary = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val since = ScanWindow.sinceMillis(prefs.getLong(K_LAST_SCAN, 0L), fullRescan)

        val rows = readInbox(context, since)
        val profileIds = MessageIngestor.profileIds(db)

        var fromMpesa = 0
        var saved = 0
        var duplicates = 0
        var quarantined = 0
        var alreadyQuarantined = 0
        var loggedOnly = 0
        var waiting = 0
        var failed = 0
        var suspect = 0
        val suspectSenders = linkedSetOf<String>()

        for (row in rows) {
            if (SenderGate.check(row.sender, isDebug) == SenderGate.Verdict.IGNORED) {
                if (SmsParser.classify(row.body) != MessageType.UNKNOWN) {
                    suspect++
                    if (suspectSenders.size < 10) suspectSenders.add(row.sender ?: "(null)")
                }
                continue
            }
            fromMpesa++

            val type = SmsParser.classify(row.body)
            if (!IngestPlanner.needsDatabase(type)) {
                loggedOnly++
                continue
            }
            // Do not flood quarantine with old payments before their profile exists.
            val target = IngestPlanner.targetProfileType(type)
            if (target != null && profileIds[target].isNullOrEmpty()) {
                waiting++
                continue
            }
            try {
                when (MessageIngestor.ingest(db, row.sender, row.body, type, row.date, profileIds)) {
                    is IngestResult.Saved -> saved++
                    is IngestResult.Duplicate -> duplicates++
                    is IngestResult.Quarantined -> quarantined++
                    is IngestResult.AlreadyQuarantined -> alreadyQuarantined++
                    is IngestResult.LoggedOnly -> loggedOnly++
                }
            } catch (t: Throwable) {
                failed++
                Log.e(TAG, "scan ingest failed type=$type", t)
            }
        }

        // Only move the checkpoint forward when nothing failed and nothing is waiting on a profile.
        if (failed == 0 && waiting == 0) {
            prefs.edit().putLong(K_LAST_SCAN, startedAt).apply()
        }

        val summary = ScanSummary(
            since, rows.size, fromMpesa, saved, duplicates, quarantined,
            alreadyQuarantined, loggedOnly, waiting, failed,
            suspect, suspectSenders.toList()
        )
        Log.d(TAG, "scan done: $summary")
        summary
    }

    /** Oldest first. The date filter runs inside the SMS provider, so it does not depend on LIMIT. */
    private fun readInbox(context: Context, since: Long): List<Row> {
        val out = ArrayList<Row>()
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            "${Telephony.Sms.DATE} > ?",
            arrayOf(since.toString()),
            "${Telephony.Sms.DATE} ASC"
        )?.use { c ->
            val a = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val b = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val d = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
            while (c.moveToNext() && out.size < SAFETY_CAP) {
                out.add(Row(c.getString(a), c.getString(b) ?: "", c.getLong(d)))
            }
        }
        return out
    }
}
