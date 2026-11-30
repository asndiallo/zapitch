package app.zapitch.data.xtream

internal object EpisodeNames {
    private val code = Regex("S\\d{1,3} ?E\\d{1,4}", RegexOption.IGNORE_CASE)
    private val edges = charArrayOf(' ', '-', ':', '.', '_')

    /** `NL - THE SHOW (2025) - S01E02 - The Title` repeats what the screen already says, so only "The Title" is kept. */
    fun shorten(title: String): String {
        val match = code.findAll(title).lastOrNull() ?: return title.trim()
        return title.substring(match.range.last + 1).trim(*edges)
    }
}
