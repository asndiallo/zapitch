package app.zapitch.domain.catalog

/**
 * Finds quality words such as "FHD", "1080p" or "H.264" in a name. A word counts only on its own: not next to a letter,
 * digit, "_" or "+", so "HDNET" and "HD+" have none. Scanned by hand, because it runs for every channel of a large
 * download.
 */
internal object QualityWords {
    private val words: Set<String> =
        setOf("8K", "4K", "UHD", "QHD", "FHD", "HD", "HQ", "LQ", "SD", "HEVC", "H264", "H265", "RAW") +
            listOf("2160", "1440", "1080", "840", "720", "576", "540", "480", "360", "240")
                .flatMap { listOf("${it}P", "${it}I") } +
            listOf("25", "30", "50", "60").map { "${it}FPS" }
    private const val LONGEST = 5

    /** Where each quality word is, in order. */
    fun find(text: String): List<IntRange> {
        var found: MutableList<IntRange>? = null
        var start = 0
        while (start < text.length) {
            if (!isWordChar(text[start])) {
                start++
                continue
            }
            var end = start
            while (end < text.length && isWordChar(text[end])) end++
            val match =
                when {
                    isWord(text, start, end) -> start until end
                    else -> dottedCodec(text, start, end)
                }
            if (match != null) {
                found = (found ?: ArrayList()).apply { add(match) }
                end = match.last + 1
            }
            start = end
        }
        return found.orEmpty()
    }

    /** `H.264` and `H.265` are the only words with a mark inside. */
    private fun dottedCodec(
        text: String,
        start: Int,
        end: Int,
    ): IntRange? {
        if (end - start != 1 || !text[start].equals('H', ignoreCase = true)) return null
        if (end + 4 > text.length || text[end] != '.') return null
        if (text[end + 1] != '2' || text[end + 2] != '6' || (text[end + 3] != '4' && text[end + 3] != '5')) return null
        if (end + 4 < text.length && isWordChar(text[end + 4])) return null
        return start until end + 4
    }

    private fun isWord(
        text: String,
        start: Int,
        end: Int,
    ): Boolean = end - start <= LONGEST && text.substring(start, end).uppercase() in words

    /** The characters regular expressions call `\w`, and "+". Only ASCII, as without Unicode classes. */
    fun isWordChar(c: Char): Boolean = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_' || c == '+'
}
