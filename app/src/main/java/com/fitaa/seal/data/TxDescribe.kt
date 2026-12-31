package com.fitaa.seal.data

/** Words for a ledger row. Pure, so the wording is tested. */
object TxDescribe {
    /** "JANE ROE TEST" -> "Jane R." (first name plus initial). */
    fun shortName(name: String?): String? {
        val parts = name?.trim()?.split(Regex("""\s+"""))?.filter { it.isNotEmpty() } ?: return null
        if (parts.isEmpty()) return null
        fun cap(s: String) = s.lowercase().replaceFirstChar { it.uppercase() }
        return if (parts.size == 1) cap(parts[0]) else cap(parts[0]) + " " + parts[1].first().uppercase() + "."
    }

    fun title(t: Transaction): String = when (t.type) {
        TransactionType.TILL_RECEIVED -> "Till payment received"
        TransactionType.PERSONAL_RECEIVED -> "Money received"
        TransactionType.SENT_TO_PERSON -> "Sent to " + (shortName(t.counterpartyName) ?: "someone")
        TransactionType.PAYBILL_PAYMENT -> "Paid to " + (t.counterpartyName ?: "paybill")
        TransactionType.TILL_PAYMENT_MADE -> "Paid to " + (t.counterpartyName ?: "a till")
        TransactionType.AIRTIME_PURCHASE -> "Airtime"
        TransactionType.FULIZA_DRAW -> "Fuliza"
        TransactionType.WITHDRAWAL -> "Withdrawal"
        TransactionType.FULIZA_REPAY -> "Fuliza repayment"
        TransactionType.MSHWARI_TO_MPESA -> "M-Shwari transfer"
        TransactionType.MANUAL_INCOME -> t.note ?: "Manual income"
        TransactionType.MANUAL_EXPENSE -> t.note ?: "Manual expense"
        TransactionType.REVERSAL_CONFIRMED -> "Reversal"
    }

    /** "from Jane R." for received money, empty otherwise. */
    fun fromLine(t: Transaction): String =
        if (CashFlow.direction(t.type) == CashFlow.Direction.IN && t.source == TxSource.SMS)
            shortName(t.counterpartyName)?.let { "from $it" } ?: "" else ""

    fun categoryLabel(t: Transaction): String = when (t.category) {
        Category.INCOME -> "INCOME"
        Category.ESSENTIAL -> "ESSENTIAL"
        Category.DEBT_SERVICING -> "DEBT"
        Category.DISCRETIONARY -> "FUN"
        null -> "UNTAGGED"
    }
}
