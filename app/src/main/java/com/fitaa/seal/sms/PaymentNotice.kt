package com.fitaa.seal.sms

import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

/** Text for the "payment received" notification. Pure, so it is unit-tested. */
object PaymentNotice {
    /** 500.0 -> "KSh 500", 1250.5 -> "KSh 1,250.50". */
    fun amountText(amount: Double): String {
        val whole = abs(amount - round(amount)) < 0.005
        val body = if (whole) String.format(Locale.US, "%,.0f", amount) else String.format(Locale.US, "%,.2f", amount)
        return "KSh $body"
    }

    /** "JANE ROE TEST" -> "Jane R." (first name plus the initial of the next word). null when there is no name. */
    fun shortName(full: String?): String? {
        val words = full?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }.orEmpty()
        if (words.isEmpty()) return null
        val first = words[0].lowercase().replaceFirstChar { it.uppercase() }
        return if (words.size == 1) first else "$first ${words[1].first().uppercaseChar()}."
    }

    fun text(amount: Double, name: String?): String =
        amountText(amount) + (shortName(name)?.let { " from $it" } ?: "")
}
