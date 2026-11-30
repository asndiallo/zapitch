package app.zapitch.domain.ondemand

import app.zapitch.domain.catalog.QualityParser

/** Reads `EN - Toy Story 5 4K (2026)` as a name, a year and a quality. */
public object TitleParser {
    public data class Result(
        val name: String,
        val year: Int?,
        val quality: String,
    )

    /** A language or service, such as "EN - ", "4K-FR - " or "|NL| ". */
    private val prefix = Regex("^(?:\\|[^|]{1,12}\\|\\s*|[A-Z0-9+]{2,4}(?:[-/][A-Z0-9+]{2,4})? - )")
    private val year = Regex("\\(((?:19|20)\\d{2})\\)")
    private val spaces = Regex("\\s+")

    public fun parse(text: String): Result {
        val trimmed = text.trim()
        val bare = trimmed.replace(prefix, "").ifBlank { trimmed }
        val foundYear = year.findAll(bare).lastOrNull()
        val withoutYear = if (foundYear != null) bare.removeRange(foundYear.range) else bare
        val parsed = QualityParser.parse(withoutYear)
        // A name that is only a quality, such as the film "HD", is kept whole.
        val name =
            parsed.title
                .ifEmpty { withoutYear }
                .replace(spaces, " ")
                .trim()
        return Result(
            name = name.ifEmpty { trimmed },
            year = foundYear?.groupValues?.get(1)?.toInt(),
            quality = if (parsed.title.isEmpty()) "" else parsed.label,
        )
    }
}
