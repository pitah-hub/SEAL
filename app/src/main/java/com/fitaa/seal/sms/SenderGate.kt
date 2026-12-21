package com.fitaa.seal.sms

/**
 * Decides, with NO database and NO Android, whether a text came from M-Pesa.
 * Real senders seen on Peter's phone: MPESA (transactions) and REVERSAL (reversal notices).
 * SAFARICOM, Okoa Jahazi and friends are promos and airtime credit, not transactions.
 * Anything not allowed is ignored, but the receiver and the inbox scan still WARN when an
 * ignored text looks like an M-Pesa message, so a missing sender is never silent.
 */
object SenderGate {
    enum class Verdict { ALLOWED, ALLOWED_DEBUG_ONLY, IGNORED }

    private val allowed = setOf("mpesa", "reversal")

    // DEBUG BUILDS ONLY: Peter's own test lines, so self-sent test texts get through.
    // Keep the repo private or delete this before any public release.
    private val debugExtra = setOf("+254103476958", "+254110280346")

    fun check(sender: String?, isDebugBuild: Boolean): Verdict {
        if (sender.isNullOrBlank()) return Verdict.IGNORED
        if (normalize(sender) in allowed) return Verdict.ALLOWED
        if (isDebugBuild && sender.trim() in debugExtra) return Verdict.ALLOWED_DEBUG_ONLY
        return Verdict.IGNORED
    }

    // "MPESA", "mpesa", "M-PESA" all become "mpesa"
    private fun normalize(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
}
