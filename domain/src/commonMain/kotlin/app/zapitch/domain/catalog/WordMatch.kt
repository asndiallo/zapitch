package app.zapitch.domain.catalog

/** Whether a name contains every word someone typed, in any order. */
public class WordMatch(
    text: String,
) {
    private val words = text.split(whitespace).filter { it.isNotEmpty() }

    public operator fun contains(name: String): Boolean = words.all { name.contains(it, ignoreCase = true) }

    private companion object {
        val whitespace = Regex("\\s+")
    }
}
