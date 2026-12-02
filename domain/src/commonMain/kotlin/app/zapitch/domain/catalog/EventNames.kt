package app.zapitch.domain.catalog

/** Recognizes channels named after what they show, such as "NFL 01: Bills vs Jets @ 1:00 PM". */
internal object EventNames {
    private val words = listOf("exclusive", "ppv", "ᴾᴾⱽ", "event")
    val pattern =
        Regex(
            "\\bvs?\\b| @ |\\d{1,2}:\\d{2}|\\d{4}-\\d\\d-\\d\\d|\\d\\s?[ap]m\\b|\\bexclusive\\b|\\bppv\\b|ᴾᴾⱽ|\\bevents?\\b",
            RegexOption.IGNORE_CASE,
        )

    fun isEvent(name: String): Boolean = mayBeEvent(name) && pattern.containsMatchIn(name)

    /**
     * False only when [pattern] can't match, so most names skip it: it runs for every channel of a large download, and
     * Android keeps native memory for every regular-expression match.
     */
    fun mayBeEvent(name: String): Boolean =
        name.any(Char::isDigit) ||
            '@' in name ||
            words.any { name.contains(it, ignoreCase = true) } ||
            name.indices.any { i ->
                name[i].equals('v', ignoreCase = true) && (i == 0 || !isAsciiWordChar(name[i - 1]))
            }

    // Narrower than any regular-expression engine's word characters, so a "v" after anything else is kept.
    private fun isAsciiWordChar(c: Char): Boolean = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_'
}
