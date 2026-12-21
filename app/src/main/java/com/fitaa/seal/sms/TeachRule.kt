package com.fitaa.seal.sms

import com.fitaa.seal.data.ParsingRule

data class TeachImpact(val matchesWaiting: Int, val conflicts: Int, val conflictTypes: List<MessageType>)

/** Pure rules for teaching Seal a new message kind. Only classification is taught, never field layouts. */
object TeachRule {
    const val MAX_PHRASES = 3
    const val MIN_PHRASE_CHARS = 8
    private const val SEP = '\u001F'

    // Parts of a message that change every time: amounts, dates, times, codes, long numbers.
    private val VARIABLE = Regex(
        listOf(
            """[Kk][Ss][Hh]\.?\s?\d[\d,]*(?:\.\d+)?""",
            """\d{1,2}/\d{1,2}/\d{2,4}""",
            """\d{1,2}:\d{2}\s?[AaPp][Mm]""",
            """\b(?=[A-Z0-9]*\d)(?=[A-Z0-9]*[A-Z])[A-Z0-9]{10}\b""",
            """\d{6,}"""
        ).joinToString("|")
    )
    private val WHITESPACE = Regex("""\s+""")

    fun containsVariablePart(phrase: String): Boolean = VARIABLE.containsMatchIn(phrase)

    fun label(type: MessageType): String = type.name.replace('_', ' ').lowercase()

    /** Fixed-wording pieces of a message, offered as tap targets. Every piece is a real substring. */
    fun suggest(message: String, max: Int = 6): List<String> =
        message.split(VARIABLE)
            .flatMap { it.split('\n', '\r') }
            .map { it.trim { c -> c.isWhitespace() || c in ".,;:!?-" } }
            .filter {
                it.length in MIN_PHRASE_CHARS..80 &&
                    it.any { c -> c.isLetter() } &&
                    it.split(WHITESPACE).size >= 2 &&
                    !containsVariablePart(it)
            }
            .distinct()
            .sortedByDescending { it.length }
            .take(max)

    private fun phraseProblem(p: String, message: String): String? = when {
        p.length < MIN_PHRASE_CHARS -> "\"$p\" is too short. Use at least $MIN_PHRASE_CHARS characters."
        p.split(WHITESPACE).size < 2 -> "\"$p\" is a single word, which is too general. Use at least two words."
        p.none { it.isLetter() } -> "\"$p\" has no words in it."
        p.contains(SEP) || p.contains('\n') || p.contains('\r') -> "A phrase must sit on one line."
        containsVariablePart(p) ->
            "\"$p\" has an amount, date, time, code or number that changes between messages. Pick the fixed words."
        !message.contains(p) -> "\"$p\" is not in this message."
        else -> null
    }

    /** null means the rule is acceptable, otherwise the message to show. */
    fun validate(
        type: MessageType,
        phrases: List<String>,
        message: String,
        existing: List<SignalRule> = emptyList()
    ): String? {
        if (type == MessageType.UNKNOWN) return "Pick what kind of message this is."
        val cleaned = phrases.map { it.trim() }
        if (cleaned.isEmpty() || cleaned.size > MAX_PHRASES) return "Use 1 to 3 phrases."
        if (cleaned.toSet().size != cleaned.size) return "Each phrase must be different."
        for (p in cleaned) {
            val problem = phraseProblem(p, message)
            if (problem != null) return problem
        }
        if (existing.any { it.type == type && it.phrases.toSet() == cleaned.toSet() }) {
            return "You already taught this rule."
        }
        return null
    }

    /** What the rule would do to the messages Seal already holds. */
    fun impact(rule: SignalRule, waiting: List<String>, stored: List<String>): TeachImpact {
        fun hit(t: String) = rule.phrases.all { t.contains(it) }
        val newlyRecognised = waiting.count { SmsParser.classify(it) == MessageType.UNKNOWN && hit(it) }
        val conflictTypes = stored
            .filter { hit(it) }
            .map { SmsParser.classify(it) }
            .filter { it != MessageType.UNKNOWN && it != rule.type }
        return TeachImpact(newlyRecognised, conflictTypes.size, conflictTypes.distinct())
    }

    fun refusal(i: TeachImpact): String? = when {
        i.conflicts > 0 ->
            "This rule also matches ${i.conflicts} messages Seal already filed as " +
                "${i.conflictTypes.joinToString { label(it) }}. Pick more specific phrases."
        i.matchesWaiting == 0 -> "This rule would not recognise any waiting message."
        else -> null
    }

    fun encode(phrases: List<String>): String = phrases.joinToString(SEP.toString())

    fun decode(stored: String): List<String> =
        stored.split(SEP).map { it.trim() }.filter { it.isNotEmpty() }

    fun toRow(type: MessageType, phrases: List<String>) = ParsingRule(
        messageType = type.name,
        signalPhrase = encode(phrases),
        fieldPattern = "{}",
        isActive = true
    )

    fun toSignalRules(rows: List<ParsingRule>): List<SignalRule> = rows.mapNotNull { r ->
        if (!r.isActive) return@mapNotNull null
        val type = MessageType.entries.firstOrNull { it.name == r.messageType } ?: return@mapNotNull null
        if (type == MessageType.UNKNOWN) return@mapNotNull null
        val phrases = decode(r.signalPhrase)
        if (phrases.isEmpty()) null else SignalRule(type, phrases)
    }

    /** Built-in rules always win. Taught rules only get a say when the built-ins say UNKNOWN. */
    fun classifyAll(text: String, taught: List<SignalRule>): MessageType {
        val builtIn = SmsParser.classify(text)
        return if (builtIn != MessageType.UNKNOWN) builtIn else SmsParser.classify(text, taught)
    }
}
