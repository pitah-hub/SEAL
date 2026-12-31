package com.fitaa.seal.sms

import com.fitaa.seal.data.ProfileType

sealed class IngestPlan {
    data class Save(val profileId: Long, val parsed: ParsedMessage) : IngestPlan()
    data class Quarantine(val reason: String) : IngestPlan()
    data class LogOnly(val type: MessageType) : IngestPlan()
}

/** Decides what to do with a message. Pure: the caller supplies the profile ids by type. */
object IngestPlanner {

    /** Which kind of profile a message belongs to. null = not saved as a transaction. */
    fun targetProfileType(type: MessageType): ProfileType? = when (type) {
        MessageType.TILL_RECEIVED,
        MessageType.TILL_TRANSFER_OUT -> ProfileType.TILL
        MessageType.PERSONAL_RECEIVED,
        MessageType.SENT_TO_PERSON,
        MessageType.PAYBILL_PAYMENT,
        MessageType.TILL_PAYMENT_MADE,
        MessageType.AIRTIME_PURCHASE,
        MessageType.FULIZA_NOTICE,
        MessageType.MSHWARI_TRANSFER,
        MessageType.AGENT_WITHDRAWAL,
        MessageType.FULIZA_REPAYMENT -> ProfileType.PERSONAL
        else -> null
    }

    /** Cheap pre-check done BEFORE the database is touched. */
    fun needsDatabase(type: MessageType): Boolean =
        type == MessageType.UNKNOWN || targetProfileType(type) != null

    fun plan(type: MessageType, text: String, profileIds: Map<ProfileType, List<Long>>): IngestPlan {
        if (type == MessageType.UNKNOWN) return IngestPlan.Quarantine("no matching rule")
        val target = targetProfileType(type) ?: return IngestPlan.LogOnly(type)

        val parsed = SmsParser.parse(type, text)
        val ids = profileIds[target].orEmpty()
        val kind = target.name.lowercase()
        return when {
            parsed == null -> IngestPlan.Quarantine("$type recognised but a required field was missing")
            ids.isEmpty() -> IngestPlan.Quarantine("no $kind profile yet")
            ids.size > 1 -> IngestPlan.Quarantine("several $kind profiles, cannot tell which one")
            else -> IngestPlan.Save(ids[0], parsed)
        }
    }
}
