package com.fitaa.seal.sms

import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.data.UnparseableMessage
import java.time.Instant

sealed class ReplayOutcome {
    object StillUnknown : ReplayOutcome()
    data class Saved(val type: MessageType) : ReplayOutcome()
    data class Recognised(val type: MessageType) : ReplayOutcome()
    data class NeedsParser(val type: MessageType, val reason: String) : ReplayOutcome()
}

data class ReplaySummary(val saved: Int, val recognised: Int, val needParser: Int) {
    fun text(): String =
        "Rule saved. Waiting messages it matched: $saved saved, " +
            "$recognised recognised but not stored yet, $needParser still need a coded parser."
}

/**
 * Pushes one quarantined message back through the same order as a live one:
 * classify, needsDatabase, then ingest. It is marked reviewed only when it was saved
 * or recognised. A message that still cannot be read keeps its place with a new reason.
 */
suspend fun replayQuarantinedSms(db: AppDatabase, m: UnparseableMessage): ReplayOutcome {
    val type = TeachRule.classifyAll(m.rawMessage, TaughtRules.load(db))
    if (type == MessageType.UNKNOWN) return ReplayOutcome.StillUnknown

    val dao = db.unparseableDao()
    if (!IngestPlanner.needsDatabase(type)) {
        dao.markReviewed(m.id)
        return ReplayOutcome.Recognised(type)
    }

    val receivedAt = runCatching { Instant.parse(m.receivedAt).toEpochMilli() }
        .getOrDefault(System.currentTimeMillis())
    return when (val r = MessageIngestor.ingest(db, m.sender, m.rawMessage, type, receivedAt)) {
        is IngestResult.Saved, is IngestResult.Duplicate -> {
            dao.markReviewed(m.id)
            ReplayOutcome.Saved(type)
        }
        is IngestResult.LoggedOnly -> {
            dao.markReviewed(m.id)
            ReplayOutcome.Recognised(type)
        }
        is IngestResult.AlreadyQuarantined -> {
            db.taughtRuleDao().setReason(m.id, r.reason)
            ReplayOutcome.NeedsParser(type, r.reason)
        }
        is IngestResult.Quarantined -> ReplayOutcome.NeedsParser(type, r.reason)
    }
}

/** Replays every waiting message that only a taught rule can recognise. */
suspend fun replayAllTaught(db: AppDatabase): ReplaySummary {
    var saved = 0
    var recognised = 0
    var needParser = 0
    for (m in db.unparseableDao().unreviewed()) {
        if (SmsParser.classify(m.rawMessage) != MessageType.UNKNOWN) continue // built-ins already know it
        when (replayQuarantinedSms(db, m)) {
            is ReplayOutcome.Saved -> saved++
            is ReplayOutcome.Recognised -> recognised++
            is ReplayOutcome.NeedsParser -> needParser++
            is ReplayOutcome.StillUnknown -> Unit
        }
    }
    return ReplaySummary(saved, recognised, needParser)
}

suspend fun teachAndReplay(db: AppDatabase, type: MessageType, phrases: List<String>): String {
    db.taughtRuleDao().insert(TeachRule.toRow(type, phrases.map { it.trim() }))
    TaughtRules.invalidate()
    return replayAllTaught(db).text()
}
