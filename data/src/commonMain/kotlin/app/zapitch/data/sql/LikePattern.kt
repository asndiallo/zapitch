package app.zapitch.data.sql

/** Turns user text into a SQL LIKE pattern in which words may have anything between them. */
internal object LikePattern {
    private val whitespace = Regex("\\s+")
    private val special = Regex("[\\\\%_]")

    fun of(text: String): String =
        words(text).joinToString(separator = "%", prefix = "%", postfix = "%", transform = ::literal)

    fun words(text: String): List<String> = text.trim().split(whitespace).filter { it.isNotEmpty() }

    /** Matches names starting with [text], whatever its words are joined by: "Night-Train" and "Night Train". */
    fun startingWith(text: String): String =
        text.map { if (it.isLetterOrDigit()) it else '_' }.joinToString("", postfix = "%")

    private fun literal(text: String): String = special.replace(text) { "\\" + it.value }
}
