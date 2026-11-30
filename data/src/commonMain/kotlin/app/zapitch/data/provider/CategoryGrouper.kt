package app.zapitch.data.provider

/** Derives the country or theme that providers put at the start of a category name. */
internal object CategoryGrouper {
    private const val MAX_PREFIX = 14
    private val separators = charArrayOf('|', '┃', ':')

    /** Panel categories often start with a country, as in "US| SPORTS" or "SWEDEN SPORT". */
    fun groupOf(categoryName: String): String =
        prefix(categoryName) ?: categoryName.trim().substringBefore(' ').orOther()

    /** Playlist groups are whole names, so "United States" and "United Kingdom" must stay apart. */
    fun groupOfPlaylistGroup(name: String): String = prefix(name) ?: name.trim().orOther()

    private fun prefix(name: String): String? {
        val cleaned = name.trim().trimStart(*separators).trim()
        val end = cleaned.indexOfAny(separators)
        return cleaned.take(end.coerceAtLeast(0)).takeIf { end in 1..MAX_PREFIX }?.orOther()
    }

    private fun String.orOther(): String = trim().uppercase().ifEmpty { "OTHER" }
}
