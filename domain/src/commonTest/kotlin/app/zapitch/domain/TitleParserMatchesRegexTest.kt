package app.zapitch.domain

import app.zapitch.domain.catalog.QualityParser
import app.zapitch.domain.ondemand.TitleParser
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Titles were read with regular expressions, then scanned by hand to spare memory on large catalogs. This keeps the
 * regular expressions as the reference, and checks the scanner reads titles exactly as they did.
 */
class TitleParserMatchesRegexTest {
    @Test
    fun readsTitlesAsTheRegularExpressionsDid() {
        val random = Random(42)
        val titles = edgeCases + List(50_000) { randomTitle(random) }
        titles.forEach { title -> assertEquals(Reference.parse(title), TitleParser.parse(title), "\"$title\"") }
    }

    private val edgeCases =
        listOf(
            "",
            "EN - Toy Story 5 4K (2026)",
            "4K-FR - Film",
            "4K/FR - Film",
            "ABCDE - Film",
            "A - Film",
            "EN- - Film",
            "en - Film",
            "|NL| Film",
            "||Film",
            "|ABCDEFGHIJKLM| Film",
            "|ABCDEFGHIJKL| Film",
            "|NL|",
            "Film (1999) (2026)",
            "Film (2026",
            "Film (1899)",
            "Film ((2001))",
            "HD",
            "EN - HD (2020)",
            "  EN - padded  ",
        )

    private val pieces =
        listOf(
            "EN",
            "4K",
            "FR",
            "NL",
            "+",
            "-",
            "/",
            " - ",
            "|",
            "| ",
            "(",
            ")",
            "(1999)",
            "(2026)",
            "19",
            "20",
            "2",
            "Toy",
            "Story",
            "Film",
            "HD",
            "FHD",
            "ᴴᴰ",
            " ",
            " ",
            "  ",
            "\t",
            "é",
            "abc",
            "ABCDE",
        )

    private fun randomTitle(random: Random): String =
        List(random.nextInt(1, 9)) { pieces.random(random) }.joinToString("")

    /** The rules as they were written before. */
    private object Reference {
        private val prefix = Regex("^(?:\\|[^|]{1,12}\\|\\s*|[A-Z0-9+]{2,4}(?:[-/][A-Z0-9+]{2,4})? - )")
        private val year = Regex("\\(((?:19|20)\\d{2})\\)")
        private val spaces = Regex("\\s+")

        fun parse(text: String): TitleParser.Result {
            val trimmed = text.trim()
            val bare = trimmed.replace(prefix, "").ifBlank { trimmed }
            val foundYear = year.findAll(bare).lastOrNull()
            val withoutYear = if (foundYear != null) bare.removeRange(foundYear.range) else bare
            val parsed = QualityParser.parse(withoutYear)
            val name =
                parsed.title
                    .ifEmpty { withoutYear }
                    .replace(spaces, " ")
                    .trim()
            return TitleParser.Result(
                name = name.ifEmpty { trimmed },
                year = foundYear?.groupValues?.get(1)?.toInt(),
                quality = if (parsed.title.isEmpty()) "" else parsed.label,
            )
        }
    }
}
