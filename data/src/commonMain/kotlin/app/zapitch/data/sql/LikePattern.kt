package app.zapitch.data.sql

import app.zapitch.domain.catalog.FoldedText

/** Turns user text into a SQL LIKE pattern in which words may have anything between them. */
internal object LikePattern {
    private val whitespace = Regex("\\s+")
    private val special = Regex("[\\\\%_]")

    fun of(text: String): String =
        words(text).joinToString(separator = "%", prefix = "%", postfix = "%", transform = ::literal)

    fun words(text: String): List<String> = text.trim().split(whitespace).filter { it.isNotEmpty() }

    /**
     * Matches names as they're searched that start with the words of [text], whatever joins them: "Night-Train" and
     * "Night Train".
     */
    fun startingWith(text: String): String {
        val spaced = FoldedText.of(text).map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("")
        return words(spaced).joinToString("%", postfix = "%")
    }

    private fun literal(text: String): String = special.replace(text) { "\\" + it.value }
}
