package app.zapitch.domain.catalog

/**
 * Whitespace as regular expressions mean it (`\s`), scanned by hand: names are read once per channel of a large
 * download, and Android keeps native memory for every regular-expression match.
 */
internal object Whitespace {
    fun isSpace(c: Char): Boolean = c == ' ' || c == '\t' || c == '\n' || c == '\u000B' || c == '\u000C' || c == '\r'

    /** Each run of whitespace becomes one space. */
    fun collapse(text: String): String {
        if (!needsCollapse(text)) return text
        val out = StringBuilder(text.length)
        var inRun = false
        for (c in text) {
            if (isSpace(c)) {
                if (!inRun) out.append(' ')
                inRun = true
            } else {
                out.append(c)
                inRun = false
            }
        }
        return out.toString()
    }

    private fun needsCollapse(text: String): Boolean {
        var previous = false
        for (c in text) {
            val space = isSpace(c)
            if (space && (previous || c != ' ')) return true
            previous = space
        }
        return false
    }
}
