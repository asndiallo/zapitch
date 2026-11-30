package app.zapitch.data.sql

/** Turns user text into a SQL LIKE pattern in which words may have anything between them. */
internal object LikePattern {
    private val whitespace = Regex("\\s+")
    private val special = Regex("[\\\\%_]")

    fun of(text: String): String =
        text
            .trim()
            .split(whitespace)
            .joinToString(separator = "%", prefix = "%", postfix = "%") { word ->
                special.replace(word) { "\\" + it.value }
            }
}
