package com.fitaa.seal.sms

import com.fitaa.seal.data.AppDatabase

/** Taught rules, loaded once and cached. Only ever read after a message came back UNKNOWN. */
object TaughtRules {
    @Volatile
    private var cache: List<SignalRule>? = null

    suspend fun load(db: AppDatabase): List<SignalRule> {
        cache?.let { return it }
        val rules = TeachRule.toSignalRules(db.taughtRuleDao().active())
        cache = rules
        return rules
    }

    fun invalidate() {
        cache = null
    }
}
