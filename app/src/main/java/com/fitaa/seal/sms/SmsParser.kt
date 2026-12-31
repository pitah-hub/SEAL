package com.fitaa.seal.sms

/** What kind of M-Pesa message this is. Not the same as TransactionType: reversal
 *  notices (initiated / failed) are never saved as transaction rows. */
enum class MessageType {
    REVERSAL_FAILED,
    REVERSAL_INITIATED,
    REVERSAL_CONFIRMED,
    FULIZA_NOTICE,
    MSHWARI_TRANSFER,
    TILL_RECEIVED,
    PERSONAL_RECEIVED,
    PAYBILL_PAYMENT,
    TILL_PAYMENT_MADE,
    SENT_TO_PERSON,
    AIRTIME_PURCHASE,
    AGENT_WITHDRAWAL,
    FULIZA_REPAYMENT,
    TILL_TRANSFER_OUT,
    NOTICE,               // errors and information: no money moved
    UNKNOWN
}

/** A message matches a rule when it contains EVERY phrase. Exact wording, case-sensitive. */
data class SignalRule(val type: MessageType, val phrases: List<String>)

/** Everything pulled out of one message. Only fields the message really carries are set. */
data class ParsedMessage(
    val type: MessageType,
    val code: String?,            // null for notices that carry no code of their own
    val amount: Double?,
    val counterpartyName: String?,
    val counterpartyPhone: String?,
    val date: String?,            // as printed, day/month/year
    val time: String?,
    val balanceAfter: Double?,
    val cost: Double?,
    val originalCode: String?,    // the transaction a reversal notice points back to
    val otherBalance: Double? = null,   // M-Shwari balance, or Fuliza outstanding
    val note: String? = null
)

object SmsParser {

    /**
     * Order matters: first match wins. Phrases come from real messages. Later these get
     * seeded into the ParsingRule table and loaded into memory once, so classify() itself
     * never touches the database.
     */
    val defaultRules: List<SignalRule> = listOf(
        SignalRule(MessageType.REVERSAL_FAILED, listOf("reversal request of", "has failed")),
        SignalRule(MessageType.REVERSAL_INITIATED, listOf("a reversal transaction has been initiated")),
        SignalRule(MessageType.REVERSAL_CONFIRMED, listOf("successfully reversed", "merchant account balance")),
        SignalRule(MessageType.FULIZA_NOTICE, listOf("Fuliza M-Pesa amount is", "outstanding amount is")),
        SignalRule(MessageType.MSHWARI_TRANSFER, listOf("transferred from M-Shwari account", "M-Shwari balance is")),
        SignalRule(MessageType.TILL_RECEIVED, listOf("received from", "New Account balance")),
        SignalRule(MessageType.PERSONAL_RECEIVED, listOf("You have received", "New M-PESA balance")),
        SignalRule(MessageType.AIRTIME_PURCHASE, listOf("You bought", "of airtime", "New M-PESA balance")),
        SignalRule(MessageType.PAYBILL_PAYMENT, listOf("for account", "New M-PESA balance")),
        SignalRule(MessageType.TILL_PAYMENT_MADE, listOf("paid to", "New M-PESA balance")),
        SignalRule(MessageType.SENT_TO_PERSON, listOf("sent to", "New M-PESA balance")),
        SignalRule(MessageType.AGENT_WITHDRAWAL, listOf("Give Ksh", "cash to", "New M-PESA balance")),
        SignalRule(MessageType.FULIZA_REPAYMENT, listOf("has been used to", "outstanding Fuliza M-PESA")),
        SignalRule(MessageType.TILL_TRANSFER_OUT, listOf("sent to", "New Merchant Account Balance")),
        SignalRule(MessageType.NOTICE, listOf("Failed. Insufficient funds")),
        SignalRule(MessageType.NOTICE, listOf("Failed. You do not have")),
        SignalRule(MessageType.NOTICE, listOf("Insufficient funds in your M-PESA account for this transaction")),
        SignalRule(MessageType.NOTICE, listOf("Failed, you have entered the wrong PIN")),
        SignalRule(MessageType.NOTICE, listOf("M-PESA PIN was changed")),
        SignalRule(MessageType.NOTICE, listOf("Your account balance was:")),
        SignalRule(MessageType.NOTICE, listOf(";Customer Send Money;", "]Completed"))
    )

    /** Pure function: text in, type out. No database, no Android, no side effects. */
    fun classify(smsText: String, rules: List<SignalRule> = defaultRules): MessageType {
        for (rule in rules) {
            if (rule.phrases.all { smsText.contains(it) }) return rule.type
        }
        return MessageType.UNKNOWN // goes to the quarantine pile, never dropped silently
    }

    /**
     * Only types backed by a REAL sample are parsed. Everything else returns null, and the
     * caller must quarantine it with a reason. Null also means a required field was missing.
     */
    fun parse(type: MessageType, text: String): ParsedMessage? = when (type) {
        MessageType.TILL_RECEIVED,
        MessageType.PERSONAL_RECEIVED,
        MessageType.SENT_TO_PERSON,
        MessageType.PAYBILL_PAYMENT,
        MessageType.TILL_PAYMENT_MADE,
        MessageType.AIRTIME_PURCHASE,
        MessageType.AGENT_WITHDRAWAL,
        MessageType.FULIZA_REPAYMENT,
        MessageType.TILL_TRANSFER_OUT -> parseMoneyMessage(type, text)

        MessageType.FULIZA_NOTICE -> {
            val code = Fields.code(text)
            val amount = Fields.amount(type, text)
            if (code == null || amount == null) null
            else ParsedMessage(
                type = type, code = code, amount = amount,
                counterpartyName = null, counterpartyPhone = null,
                date = null, time = null,                    // a Fuliza notice has no transaction date
                balanceAfter = null,
                cost = Fields.accessFee(text),               // the access fee is the only real cost
                originalCode = null,
                otherBalance = Fields.otherBalance(type, text),
                note = Fields.dueDate(text)?.let { "Fuliza due $it" }
            )
        }

        MessageType.MSHWARI_TRANSFER -> {
            val code = Fields.code(text)
            val amount = Fields.amount(type, text)
            if (code == null || amount == null) null
            else ParsedMessage(
                type = type, code = code, amount = amount,
                counterpartyName = null, counterpartyPhone = null,
                date = Fields.date(text), time = Fields.time(text),
                balanceAfter = Fields.balance(type, text),   // the M-PESA wallet balance
                cost = Fields.cost(text),
                originalCode = null,
                otherBalance = Fields.otherBalance(type, text) // the M-Shwari balance
            )
        }

        MessageType.REVERSAL_FAILED -> {
            val original = Fields.originalCode(type, text)
            if (original == null) null
            else ParsedMessage(type, null, null, null, null, null, null, null, null, original)
        }

        else -> null // reversal initiated / confirmed wait for real samples
    }

    private fun parseMoneyMessage(type: MessageType, text: String): ParsedMessage? {
        val code = Fields.code(text)
        val amount = Fields.amount(type, text)
        if (code == null || amount == null) return null
        val who = Fields.counterparty(type, text)
        return ParsedMessage(
            type = type,
            code = code,
            amount = amount,
            counterpartyName = who?.name,
            counterpartyPhone = who?.phoneOrRef,
            date = Fields.date(text),
            time = Fields.time(text),
            balanceAfter = Fields.balance(type, text),
            cost = Fields.cost(text),
            originalCode = null
        )
    }
}
