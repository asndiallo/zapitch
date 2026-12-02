package app.zapitch.domain.catalog

/** Separates a channel's name from the quality written into it. */
public object QualityParser {
    public data class Result(
        /** The name without quality, for display. */
        val title: String,
        /** Comparable form of [title]. */
        val stem: String,
        /** Such as "FHD RAW", or empty when the name states no quality. */
        val label: String,
        /** Higher is better. */
        val rank: Int,
    )

    private val edges = charArrayOf(' ', '-', '|', ':', '/')

    private val resolutionRank =
        mapOf(
            "4K" to 60,
            "UHD" to 60,
            "2160P" to 60,
            "QHD" to 55,
            "1440P" to 55,
            "FHD" to 50,
            "1080P" to 50,
            "1080I" to 49,
            "HD" to 40,
            "720P" to 40,
            "HQ" to 40,
            "840P" to 40,
            // Usually an upscale with a label TVs can't honor, so never the automatic choice over HD.
            "8K" to 35,
            "SD" to 20,
            "576P" to 20,
            "576I" to 20,
            "540P" to 20,
            "480P" to 18,
            "480I" to 18,
            "360P" to 10,
            "LQ" to 10,
            "240P" to 5,
        )
    private const val UNSTATED_RANK = 30

    public fun parse(name: String): Result {
        val plain = Superscripts.toPlain(name)
        val words = QualityWords.find(plain)
        val found = words.map { plain.substring(it).uppercase() }.distinct()
        val title = Whitespace.collapse(withoutEmptyBrackets(blankedOut(plain, words))).trim(*edges)
        val best = found.mapNotNull { resolutionRank[it] }.maxOrNull() ?: UNSTATED_RANK
        // Among equals, the plain version is the safest to play.
        val rank = best * 10 - found.count { it !in resolutionRank }
        return Result(title, stemOf(title), found.joinToString(" "), rank)
    }

    private fun stemOf(title: String): String = Whitespace.collapse(title.uppercase().replace('/', ' ')).trim()

    private fun blankedOut(
        text: String,
        ranges: List<IntRange>,
    ): String = ranges.foldRight(text) { range, result -> result.replaceRange(range, " ") }

    /** Removes `()`, `[ ]`, `(/)` and the like, which quality words leave behind. */
    private fun withoutEmptyBrackets(text: String): String {
        if ('(' !in text && '[' !in text) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val end = if (text[i] == '(' || text[i] == '[') emptyBracketsEnd(text, i) else -1
            if (end < 0) {
                out.append(text[i++])
            } else {
                out.append(' ')
                i = end
            }
        }
        return out.toString()
    }

    /** Where empty brackets opened at [open] end, or -1. Between them only spaces and `/`, `|` or `-`. */
    private fun emptyBracketsEnd(
        text: String,
        open: Int,
    ): Int {
        var i = open + 1
        while (i < text.length && Whitespace.isSpace(text[i])) i++
        while (i < text.length && text[i] in "/|-") i++
        while (i < text.length && Whitespace.isSpace(text[i])) i++
        return if (i < text.length && (text[i] == ')' || text[i] == ']')) i + 1 else -1
    }
}
