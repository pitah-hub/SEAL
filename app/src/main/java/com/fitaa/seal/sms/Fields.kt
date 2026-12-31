package com.fitaa.seal.sms

data class Counterparty(val name: String, val phoneOrRef: String?)

/**
 * Shared field extractors. Pure functions, no Android, no database.
 * Every pattern here was checked against real M-Pesa texts. Quirks they handle:
 *  - Ksh in any case: "Ksh100.00", "Ksh 20.00" (space), "Ksh.0.00" (stray dot)
 *  - thousands commas: "Ksh14,401.32"
 *  - single-digit day/month: "3/3/26", "6/2/26" (day/month/year)
 *  - a due date is NOT a transaction date ("due on 01/04/26." has no "at <time>")
 */
object Fields {
    private val OPT = RegexOption.IGNORE_CASE
    private const val MONEY = """Ksh\.?\s?([\d,]+\.\d{2})"""
    private const val DATE = """\d{1,2}/\d{1,2}/\d{2}"""

    private val CODE = Regex("""^\s*([A-Z0-9]{10})\s""")
    private val DATE_TIME = Regex("""\b[Oo]n\s+($DATE)\s+at\s+(\d{1,2}:\d{2}\s?[AP]M)""")

    private val AMOUNT_RECEIVED_PERSONAL = Regex("""received\s+$MONEY""", OPT)
    private val AMOUNT_RECEIVED_TILL = Regex("""$MONEY\s+received""", OPT)
    private val AMOUNT_SENT = Regex("""$MONEY\s+sent to""", OPT)
    private val AMOUNT_PAID = Regex("""$MONEY\s+paid to""", OPT)
    private val AMOUNT_AIRTIME = Regex("""bought\s+$MONEY\s+of airtime""", OPT)

    private val AMOUNT_WITHDRAWN = Regex("""Give\s+$MONEY\s+cash to""", OPT)
    private val AMOUNT_REPAID = Regex("""$MONEY\s+from your M-PESA has been used""", OPT)
    private val BALANCE_REPAID = Regex("""M-PESA balance is\s+(?:Ksh\.?\s?)?([\d,]+\.\d{2})""", OPT)
    private val AGENT = Regex("""cash to\s+(.+?)\s+New M-PESA balance""")
    private val BALANCE_PERSONAL = Regex("""New M-PESA balance is\s+$MONEY""", OPT)
    private val BALANCE_TILL = Regex("""New Account balance is\s+$MONEY""", OPT)
    private val BALANCE_MERCHANT = Regex("""merchant account balance is\s+$MONEY""", OPT)
    private val COST = Regex("""Transaction cost,?\s+$MONEY""", OPT)

    private val FROM = Regex("""received\s+Ksh\.?\s?[\d,.]+\s+from\s+(.+?)\s+on\s+$DATE""", OPT)
    private val SENT_TO = Regex("""sent to\s+(.+?)\s+on\s+$DATE""")
    private val PAYBILL = Regex("""sent to\s+(.+?)\s+for account\s+(\S+)\s+on\s+$DATE""")
    private val PAID_TO = Regex("""paid to\s+(.+?)\.?\s+on\s+$DATE""")
    // Real till text: "received from 254700000003 JANE ROE TEST. New Account balance is ..."
    private val TILL_FROM = Regex("""received from\s+(\+?\d[\d*#]{5,})\s+(.+?)\.?\s+New Account balance""")
    // Fuliza notice (real sample): "Fuliza M-Pesa amount is Ksh 20.00. Access Fee charged Ksh 0.20.
    //   Total Fuliza M-Pesa outstanding amount is Ksh47.42 due on 01/04/26."
    private val FULIZA_AMOUNT = Regex("""Fuliza M-Pesa amount is\s+$MONEY""", OPT)
    private val FULIZA_FEE = Regex("""Access Fee charged\s+$MONEY""", OPT)
    private val FULIZA_OUTSTANDING = Regex("""outstanding amount is\s+$MONEY""", OPT)
    private val FULIZA_DUE = Regex("""due on\s+($DATE)""")
    // M-Shwari transfer (real sample): "Ksh30.00 transferred from M-Shwari account on 6/2/26 at 8:42 AM.
    //   M-Shwari balance is Ksh14,401.32 .M-PESA balance is Ksh30.00 ."
    private val MSHWARI_AMOUNT = Regex("""$MONEY\s+transferred from M-Shwari account""", OPT)
    private val MSHWARI_BALANCE = Regex("""M-Shwari balance is\s+$MONEY""", OPT)
    private val WALLET_BALANCE_PLAIN = Regex("""M-PESA balance is\s+$MONEY""", OPT)
    private val REVERSAL_FAILED_CODE = Regex("""reversal request of\s+([A-Z0-9]{10})\s+has failed""")
    private val TRAILING_NUMBER = Regex("""^(.*\S)\s+(\+?\d[\d*]{5,})$""")

    fun code(text: String): String? = CODE.find(text)?.groupValues?.get(1)
    fun date(text: String): String? = DATE_TIME.find(text)?.groupValues?.get(1)
    fun time(text: String): String? = DATE_TIME.find(text)?.groupValues?.get(2)
    fun cost(text: String): Double? = money(COST, text)

    /** Fuliza charges an access fee instead of a "transaction cost". */
    fun accessFee(text: String): Double? = money(FULIZA_FEE, text)
    fun dueDate(text: String): String? = FULIZA_DUE.find(text)?.groupValues?.get(1)

    /** The other balance a text carries: M-Shwari balance, or the Fuliza amount still owed. */
    fun otherBalance(type: MessageType, text: String): Double? = when (type) {
        MessageType.FULIZA_NOTICE -> money(FULIZA_OUTSTANDING, text)
        MessageType.MSHWARI_TRANSFER -> money(MSHWARI_BALANCE, text)
        else -> null
    }

    /** The transaction a reversal notice points back to. Only the failed-reversal wording is
     *  backed by a real sample so far. */
    fun originalCode(type: MessageType, text: String): String? = when (type) {
        MessageType.REVERSAL_FAILED -> REVERSAL_FAILED_CODE.find(text)?.groupValues?.get(1)
        else -> null
    }

    fun amount(type: MessageType, text: String): Double? = when (type) {
        MessageType.PERSONAL_RECEIVED -> money(AMOUNT_RECEIVED_PERSONAL, text)
        MessageType.TILL_RECEIVED -> money(AMOUNT_RECEIVED_TILL, text) // verified on a real till sample
        MessageType.SENT_TO_PERSON, MessageType.PAYBILL_PAYMENT -> money(AMOUNT_SENT, text)
        MessageType.TILL_PAYMENT_MADE -> money(AMOUNT_PAID, text)
        MessageType.AIRTIME_PURCHASE -> money(AMOUNT_AIRTIME, text)
        MessageType.FULIZA_NOTICE -> money(FULIZA_AMOUNT, text)
        MessageType.MSHWARI_TRANSFER -> money(MSHWARI_AMOUNT, text)
        MessageType.AGENT_WITHDRAWAL -> money(AMOUNT_WITHDRAWN, text)
        MessageType.FULIZA_REPAYMENT -> money(AMOUNT_REPAID, text)
        MessageType.TILL_TRANSFER_OUT -> money(AMOUNT_SENT, text)
        else -> null
    }

    fun balance(type: MessageType, text: String): Double? = when (type) {
        MessageType.TILL_RECEIVED -> money(BALANCE_TILL, text) // verified on a real till sample
        MessageType.REVERSAL_CONFIRMED -> money(BALANCE_MERCHANT, text) // same
        MessageType.MSHWARI_TRANSFER -> money(WALLET_BALANCE_PLAIN, text) // the wallet balance, not M-Shwari's
        MessageType.UNKNOWN, MessageType.REVERSAL_INITIATED, MessageType.REVERSAL_FAILED,
        MessageType.FULIZA_NOTICE -> null
        MessageType.TILL_TRANSFER_OUT -> money(BALANCE_MERCHANT, text)
        MessageType.FULIZA_REPAYMENT -> money(BALANCE_REPAID, text)
        else -> money(BALANCE_PERSONAL, text)
    }

    fun counterparty(type: MessageType, text: String): Counterparty? = when (type) {
        MessageType.TILL_RECEIVED -> TILL_FROM.find(text)?.let {
            Counterparty(clean(it.groupValues[2]), it.groupValues[1])
        }
        MessageType.PERSONAL_RECEIVED -> FROM.find(text)?.let { split(it.groupValues[1]) }
        MessageType.SENT_TO_PERSON -> SENT_TO.find(text)?.let { split(it.groupValues[1]) }
        MessageType.TILL_PAYMENT_MADE -> PAID_TO.find(text)?.let { Counterparty(clean(it.groupValues[1]), null) }
        MessageType.PAYBILL_PAYMENT -> PAYBILL.find(text)?.let {
            Counterparty(clean(it.groupValues[1]), it.groupValues[2])
        }
        MessageType.AGENT_WITHDRAWAL -> AGENT.find(text)?.let { Counterparty(clean(it.groupValues[1]), null) }
        MessageType.TILL_TRANSFER_OUT -> SENT_TO.find(text)?.let { split(it.groupValues[1]) }
        else -> null
    }

    private fun money(pattern: Regex, text: String): Double? =
        pattern.find(text)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()

    private fun clean(s: String) = s.trim().replace(Regex("""\s+"""), " ")

    /** "ESTHER  KAMAU 0713538568" -> name + number. "KCB 1 501901" -> name + reference. */
    private fun split(who: String): Counterparty {
        val c = clean(who)
        val m = TRAILING_NUMBER.find(c) ?: return Counterparty(c, null)
        return Counterparty(m.groupValues[1], m.groupValues[2])
    }
}
