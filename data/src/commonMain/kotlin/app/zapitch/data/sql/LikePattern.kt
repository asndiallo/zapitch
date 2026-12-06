package app.zapitch.data.sql

/** Turns user text into a SQL LIKE pattern in which words may have anything between them. */
internal object LikePattern {
    private val whitespace = Regex("\\s+")
    private val special = Regex("[\\\\%_]")

    fun of(text: String): String =
        words(text).joinToString(separator = "%", prefix = "%", postfix = "%", transform = ::literal)

    fun words(text: String): List<String> = text.trim().split(whitespace).filter { it.isNotEmpty() }

    /** Matches text holding [genre], as [GenreText] keeps it. */
    fun genre(genre: String): String = "%${GenreText.SEPARATOR}${literal(genre)}${GenreText.SEPARATOR}%"

    private fun literal(text: String): String = special.replace(text) { "\\" + it.value }
}
