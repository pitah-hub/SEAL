package com.fitaa.seal.data

import androidx.room.withTransaction

/** The only place that writes percentages, rule changes and set-asides. Returns null on success, else a message. */
class AllocationRepository(private val db: AppDatabase) {
    private val dao = db.allocationDao()

    /** Raising (or a first set-up) applies at once and is logged as APPLIED. */
    suspend fun applyNow(profileId: Long, new: Percents, now: Long): String? = db.withTransaction {
        val cur = dao.profile(profileId)
        if (cur == null) {
            "Till profile not found."
        } else if (dao.pendingFor(profileId) != null) {
            "A change is already waiting. Confirm or cancel it first."
        } else {
            val old = Percents(cur.savingsPercent, cur.reinvestPercent)
            when (val d = FrictionPolicy.decide(old, new)) {
                is FrictionDecision.Invalid -> d.reason
                FrictionDecision.NoChange -> null
                FrictionDecision.RequiresWait -> "Lowering needs a reason and a wait."
                FrictionDecision.ApplyNow -> {
                    dao.setPercents(profileId, new.savings, new.reinvest)
                    dao.insertChange(
                        RuleChange(
                            profileId = profileId,
                            oldSavings = old.savings,
                            oldReinvest = old.reinvest,
                            newSavings = new.savings,
                            newReinvest = new.reinvest,
                            reason = "",
                            requestedAt = now,
                            effectiveAt = now,
                            status = RuleChangeStatus.APPLIED
                        )
                    )
                    null
                }
            }
        }
    }

    /** Lowering: needs a reason, then waits coolOffMs before it can be confirmed. */
    suspend fun requestLowering(
        profileId: Long,
        new: Percents,
        reason: String,
        now: Long,
        coolOffMs: Long
    ): String? = db.withTransaction {
        val cur = dao.profile(profileId)
        if (cur == null) {
            "Till profile not found."
        } else if (dao.pendingFor(profileId) != null) {
            "A change is already waiting. Confirm or cancel it first."
        } else {
            val old = Percents(cur.savingsPercent, cur.reinvestPercent)
            when (val d = FrictionPolicy.decide(old, new)) {
                is FrictionDecision.Invalid -> d.reason
                FrictionDecision.NoChange -> "Nothing changed."
                FrictionDecision.ApplyNow -> "Raising needs no wait. Use Apply instead."
                FrictionDecision.RequiresWait ->
                    if (!FrictionPolicy.reasonOk(reason)) {
                        "Write at least ${FrictionPolicy.MIN_REASON_CHARS} characters."
                    } else {
                        dao.insertChange(
                            RuleChange(
                                profileId = profileId,
                                oldSavings = old.savings,
                                oldReinvest = old.reinvest,
                                newSavings = new.savings,
                                newReinvest = new.reinvest,
                                reason = reason.trim(),
                                requestedAt = now,
                                effectiveAt = now + coolOffMs,
                                status = RuleChangeStatus.PENDING
                            )
                        )
                        null
                    }
            }
        }
    }

    suspend fun confirmPending(changeId: Long, now: Long): String? = db.withTransaction {
        val c = dao.changeById(changeId)
        val cur = c?.let { dao.profile(it.profileId) }
        if (c == null || cur == null) {
            "That request no longer exists."
        } else if (c.status != RuleChangeStatus.PENDING) {
            "That request is no longer waiting."
        } else if (!FrictionPolicy.canConfirm(c.effectiveAt, now)) {
            "The wait is not over yet."
        } else if (cur.savingsPercent != c.oldSavings || cur.reinvestPercent != c.oldReinvest) {
            "Your rules changed after this request. Cancel it and ask again."
        } else {
            val problem = FrictionPolicy.validate(Percents(c.newSavings, c.newReinvest))
            if (problem != null) {
                problem
            } else {
                dao.setPercents(cur.id, c.newSavings, c.newReinvest)
                dao.setChangeStatus(c.id, RuleChangeStatus.APPLIED)
                null
            }
        }
    }

    suspend fun cancelPending(changeId: Long): Unit = db.withTransaction {
        val c = dao.changeById(changeId)
        if (c != null && c.status == RuleChangeStatus.PENDING) {
            dao.setChangeStatus(c.id, RuleChangeStatus.CANCELLED)
        }
        Unit
    }

    /** Records today's set-aside. Calling it again for the same day updates the same row. */
    suspend fun confirmSetAside(profileId: Long, dayKey: String, amounts: AllocationAmounts, now: Long): String? =
        db.withTransaction {
            if (amounts.total <= 0.0) {
                "Nothing to set aside."
            } else {
                val existing = dao.findSetAside(profileId, dayKey)
                val merged = SetAsideBook.merge(
                    existing,
                    SetAside(
                        profileId = profileId,
                        dayKey = dayKey,
                        saved = amounts.saved,
                        reinvested = amounts.reinvested,
                        confirmedAt = now
                    )
                )
                if (existing == null) dao.insertSetAside(merged) else dao.updateSetAside(merged)
                null
            }
        }
}
