package com.fitaa.seal.data

data class DigestGroup(val signature: String, val count: Int, val sample: String)
data class Digest(val totalMessages: Int, val totalKinds: Int, val top: List<DigestGroup>)

/**
 * Clusters unrecognised messages by their wording, ignoring the parts that change
 * (code, numbers, amounts). 400 messages usually collapse into a dozen kinds.
 * Pure, so it is unit-tested.
 */
object MessageSignature {
    private val LEADING_CODE = Regex("""^\s*[A-Z0-9]{10}\s+""")
    private val NUMBERS = Regex("""[0-9][0-9,./:*]*""")
    private val SPACES = Regex("""\s+""")

    fun of(text: String, words: Int = 5): String =
        text.replace(LEADING_CODE, "")
            .lowercase()
            .replace(NUMBERS, "#")
            .replace(SPACES, " ")
            .trim()
            .split(' ')
            .take(words)
            .joinToString(" ")

    fun digest(texts: List<String>, top: Int = 15): Digest {
        val groups = texts.groupBy { of(it) }
        val ranked = groups.entries
            .sortedByDescending { it.value.size }
            .take(top)
            .map { DigestGroup(it.key, it.value.size, it.value.first()) }
        return Digest(texts.size, groups.size, ranked)
    }
}
