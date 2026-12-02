package app.zapitch.domain.ondemand

import app.zapitch.domain.catalog.QualityParser
import app.zapitch.domain.catalog.Whitespace

/**
 * Reads `EN - Toy Story 5 4K (2026)` as a name, a year and a quality. Scanned by hand, because it runs for every film
 * and show of a catalog, and Android keeps native memory for every regular-expression match.
 */
public object TitleParser {
    public data class Result(
        val name: String,
        val year: Int?,
        val quality: String,
    )

    private const val MAX_BARRED = 12

    public fun parse(text: String): Result {
        val trimmed = text.trim()
        val bare = trimmed.substring(prefixLength(trimmed)).ifBlank { trimmed }
        val foundYear = lastYear(bare)
        val withoutYear = if (foundYear != null) bare.removeRange(foundYear) else bare
        val parsed = QualityParser.parse(withoutYear)
        // A name that is only a quality, such as the film "HD", is kept whole.
        val name = Whitespace.collapse(parsed.title.ifEmpty { withoutYear }).trim()
        return Result(
            name = name.ifEmpty { trimmed },
            year = foundYear?.let { bare.substring(it.first + 1, it.last).toInt() },
            quality = if (parsed.title.isEmpty()) "" else parsed.label,
        )
    }

    /** A language or service before the name, such as "EN - ", "4K-FR - " or "|NL| ". */
    private fun prefixLength(text: String): Int = barredLength(text).takeIf { it > 0 } ?: codesLength(text)

    /** `|NL| `: up to 12 characters between bars, and the spaces after. */
    private fun barredLength(text: String): Int {
        if (!text.startsWith('|')) return 0
        val close = text.indexOf('|', 1)
        if (close - 1 !in 1..MAX_BARRED) return 0
        var end = close + 1
        while (end < text.length && Whitespace.isSpace(text[end])) end++
        return end
    }

    /** `EN - ` or `4K-FR - `: one or two codes of 2 to 4 capitals, digits or "+". */
    private fun codesLength(text: String): Int {
        var end = codeEnd(text, 0)
        if (end < 0) return 0
        if (end < text.length && (text[end] == '-' || text[end] == '/')) {
            end = codeEnd(text, end + 1)
            if (end < 0) return 0
        }
        return if (text.startsWith(" - ", end)) end + 3 else 0
    }

    private fun codeEnd(
        text: String,
        start: Int,
    ): Int {
        var end = start
        while (end < text.length && isCodeChar(text[end])) end++
        return if (end - start in 2..4) end else -1
    }

    private fun isCodeChar(c: Char): Boolean = c in 'A'..'Z' || c in '0'..'9' || c == '+'

    /** The last `(1999)` or `(2026)`, brackets included. */
    private fun lastYear(text: String): IntRange? {
        var found: IntRange? = null
        var open = text.indexOf('(')
        while (open >= 0) {
            if (isYear(text, open)) found = open..open + 5
            open = text.indexOf('(', open + 1)
        }
        return found
    }

    private fun isYear(
        text: String,
        open: Int,
    ): Boolean {
        if (open + 5 >= text.length || text[open + 5] != ')') return false
        val century = text.substring(open + 1, open + 3)
        return (century == "19" || century == "20") && text[open + 3] in '0'..'9' && text[open + 4] in '0'..'9'
    }
}
