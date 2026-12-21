package com.fitaa.seal.settings

import com.fitaa.seal.security.PinHasher

object PinChange {
    /** null means the three entries are acceptable. The current PIN is checked against the stored hash elsewhere. */
    fun validate(current: String, new: String, repeat: String): String? = when {
        current.isEmpty() -> "Enter your current PIN."
        !PinHasher.isValidFormat(new) -> "Use 4 to 6 digits for the new PIN."
        new != repeat -> "The two new PINs do not match."
        new == current -> "The new PIN is the same as the old one."
        else -> null
    }
}

object ProfileEdit {
    fun validateTill(till: String): String? =
        if (till.length in 5..10 && till.all { it.isDigit() }) null else "A till number is 5 to 10 digits."

    fun cleanName(name: String): String? =
        name.trim().replace(Regex("""\s+"""), " ").take(40).ifBlank { null }
}
