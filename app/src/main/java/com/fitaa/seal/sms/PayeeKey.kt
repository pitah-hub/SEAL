package com.fitaa.seal.sms

/**
 * A stable label for "who the money went to", so a category can be remembered per payee.
 * Received money has no payee key: it is income, nothing to tag.
 */
object PayeeKey {
    private val SPACES = Regex("""\s+""")

    private fun norm(s: String?): String? =
        s?.lowercase()?.replace(SPACES, " ")?.trim()?.takeIf { it.isNotEmpty() }

    fun of(type: MessageType, name: String?, phoneOrRef: String?): String? = when (type) {
        // a phone number is steadier than a name spelled two ways
        MessageType.SENT_TO_PERSON -> norm(phoneOrRef) ?: norm(name)
        // same paybill, different account numbers can be different things (rent vs school fees)
        MessageType.PAYBILL_PAYMENT -> listOfNotNull(norm(name), norm(phoneOrRef)).joinToString("|").ifEmpty { null }
        MessageType.TILL_PAYMENT_MADE -> norm(name)
        MessageType.AIRTIME_PURCHASE -> "airtime"
        MessageType.FULIZA_NOTICE -> "fuliza"
        else -> null
    }
}
