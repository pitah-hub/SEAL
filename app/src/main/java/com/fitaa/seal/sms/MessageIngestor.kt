package com.fitaa.seal.sms

import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.data.Category
import com.fitaa.seal.data.ProfileType
import com.fitaa.seal.data.Transaction
import com.fitaa.seal.data.TransactionType
import com.fitaa.seal.data.TxSource
import com.fitaa.seal.data.UnparseableMessage
import java.time.Instant

sealed class IngestResult {
    data class Saved(val id: Long, val profileId: Long, val code: String) : IngestResult()
    data class Duplicate(val code: String) : IngestResult()
    data class Quarantined(val id: Long, val reason: String) : IngestResult()
    data class AlreadyQuarantined(val reason: String) : IngestResult()
    data class LoggedOnly(val type: MessageType) : IngestResult()
}

object MessageIngestor {

    /** The real profiles by type. TEST profiles are left out on purpose. */
    suspend fun profileIds(db: AppDatabase): Map<ProfileType, List<Long>> =
        db.profileDao().getAll()
            .filter { it.type != ProfileType.TEST }
            .groupBy({ it.type }, { it.id })

    /** Call only after the sender gate and classify() have passed, and only when
     *  IngestPlanner.needsDatabase(type) is true. A scan passes profileIds once for the whole inbox.
     *  An UNKNOWN message gets one more chance here: the rules the owner taught. Built-in rules win. */
    suspend fun ingest(
        db: AppDatabase,
        sender: String?,
        text: String,
        type: MessageType,
        receivedAt: Long,
        profileIds: Map<ProfileType, List<Long>>? = null
    ): IngestResult {
        val effective =
            if (type == MessageType.UNKNOWN) SmsParser.classify(text, TaughtRules.load(db)) else type

        if (effective != MessageType.UNKNOWN && !IngestPlanner.needsDatabase(effective)) {
            // Recognised by a taught rule, but nothing is stored for this kind yet.
            db.taughtRuleDao().markReviewedByRaw(text)
            return IngestResult.LoggedOnly(effective)
        }

        val idsMap = profileIds ?: if (IngestPlanner.targetProfileType(effective) != null) profileIds(db) else emptyMap()

        return when (val plan = IngestPlanner.plan(effective, text, idsMap)) {
            is IngestPlan.Save -> {
                val p = plan.parsed
                val code = requireNotNull(p.code)
                val key = PayeeKey.of(effective, p.counterpartyName, p.counterpartyPhone)
                // money received is income; a remembered payee rule tags the rest
                val category = defaultCategory(effective) ?: key?.let { db.payeeRuleDao().find(it)?.category }
                val id = db.transactionDao().insert(
                    Transaction(
                        profileId = plan.profileId,
                        code = code,
                        type = toTransactionType(effective),
                        amount = requireNotNull(p.amount),
                        counterpartyName = p.counterpartyName,
                        counterpartyPhone = p.counterpartyPhone,
                        date = p.date ?: "",
                        time = p.time ?: "",
                        balanceAfter = p.balanceAfter,
                        cost = p.cost,
                        rawMessage = text,
                        timestamp = receivedAt,
                        sender = sender,
                        otherBalance = p.otherBalance,
                        category = category,
                        source = TxSource.SMS,
                        note = p.note,
                        payeeKey = key,
                        savedAt = System.currentTimeMillis()
                    )
                )
                // A copy of this text may be waiting in Unparsed from before the rule was taught.
                if (type == MessageType.UNKNOWN) db.taughtRuleDao().markReviewedByRaw(text)
                // -1 means the unique (profileId, code) index rejected it: already saved
                if (id == -1L) IngestResult.Duplicate(code) else IngestResult.Saved(id, plan.profileId, code)
            }
            is IngestPlan.Quarantine -> {
                if (db.unparseableDao().countByRaw(text) > 0) {
                    return IngestResult.AlreadyQuarantined(plan.reason)
                }
                val id = db.unparseableDao().insert(
                    UnparseableMessage(
                        rawMessage = text,
                        receivedAt = Instant.ofEpochMilli(receivedAt).toString(),
                        sender = sender,
                        reason = plan.reason
                    )
                )
                IngestResult.Quarantined(id, plan.reason)
            }
            is IngestPlan.LogOnly -> IngestResult.LoggedOnly(plan.type)
        }
    }

    private fun defaultCategory(type: MessageType): Category? = when (type) {
        MessageType.TILL_RECEIVED, MessageType.PERSONAL_RECEIVED -> Category.INCOME
        MessageType.FULIZA_NOTICE -> Category.DEBT_SERVICING   // applies to the access fee
        MessageType.FULIZA_REPAYMENT -> Category.DEBT_SERVICING
        else -> null
    }

    private fun toTransactionType(type: MessageType): TransactionType = when (type) {
        MessageType.TILL_RECEIVED -> TransactionType.TILL_RECEIVED
        MessageType.PERSONAL_RECEIVED -> TransactionType.PERSONAL_RECEIVED
        MessageType.SENT_TO_PERSON -> TransactionType.SENT_TO_PERSON
        MessageType.PAYBILL_PAYMENT -> TransactionType.PAYBILL_PAYMENT
        MessageType.TILL_PAYMENT_MADE -> TransactionType.TILL_PAYMENT_MADE
        MessageType.AIRTIME_PURCHASE -> TransactionType.AIRTIME_PURCHASE
        MessageType.FULIZA_NOTICE -> TransactionType.FULIZA_DRAW
        MessageType.MSHWARI_TRANSFER -> TransactionType.MSHWARI_TO_MPESA
        MessageType.AGENT_WITHDRAWAL -> TransactionType.WITHDRAWAL
        MessageType.FULIZA_REPAYMENT -> TransactionType.FULIZA_REPAY
        MessageType.TILL_TRANSFER_OUT -> TransactionType.SENT_TO_PERSON
        else -> error("$type is not saved as a transaction")
    }
}
