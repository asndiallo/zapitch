package app.zapitch.domain.model

/** The genres in a provider's genre text, such as "Drama, Romance" or "Action & Adventure / Sci-Fi & Fantasy". */
public object Genres {
    // Plain characters rather than a pattern: shows' genres are split once per show of a large list.
    private val separators = charArrayOf(',', '/', '|', '&', ';')

    /** Lowercase, in the order written, without repeats. */
    public fun of(text: String): List<String> =
        text
            .split(*separators)
            .flatMap { it.split(" - ") }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
}
