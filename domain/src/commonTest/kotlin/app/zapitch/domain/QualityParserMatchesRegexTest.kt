package app.zapitch.domain

import app.zapitch.domain.catalog.QualityParser
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The quality rules were written as regular expressions, then scanned by hand to spare memory on large catalogs. This
 * keeps the regular expressions as the reference, and checks the scanner reads names exactly as they did.
 */
class QualityParserMatchesRegexTest {
    @Test
    fun readsNamesAsTheRegularExpressionsDid() {
        val random = Random(42)
        val names = edgeCases + List(50_000) { randomName(random) }
        names.forEach { name -> assertEquals(Reference.parse(name), QualityParser.parse(name), "\"$name\"") }
    }

    private val edgeCases =
        listOf(
            "",
            " ",
            "HD",
            "hd",
            "H.264",
            "h.265 HD",
            "H.2645",
            "H.26",
            "AH.264",
            "H.264+",
            "HD+",
            "+HD",
            "HD_",
            "_HD",
            "TÉLÉHD",
            "ÉHDÉ",
            "ESPN ² HD",
            "ESPN ᴴᴰ²",
            "ᴴᴰ",
            "SPORT ²³",
            "( )",
            "( HD )",
            "[FHD]",
            "(/)",
            "( / | - )",
            "( ( HD ) )",
            "(]",
            "[ / ) x",
            "TF1\t\tHD",
            "A\u000BB",
            "1080p60FPS",
            "1080P 60FPS",
            "HD/FHD",
            "HD|FHD",
            " - HD - ",
            "4K-FR",
        )

    private val pieces =
        listOf(
            "HD",
            "hd",
            "FHD",
            "4K",
            "8k",
            "UHD",
            "SD",
            "RAW",
            "HEVC",
            "H.264",
            "H264",
            "h.265",
            "H.",
            "1080p",
            "1080I",
            "720",
            "60FPS",
            "fps",
            "ᴴᴰ",
            "ᶠᴴᴰ",
            "ᴿᴬᵂ",
            "²",
            "⁶⁰ᶠᵖˢ",
            "ESPN",
            "TF1",
            "Sky",
            "Sports",
            "é",
            "ß",
            "+",
            "_",
            "(",
            ")",
            "[",
            "]",
            "/",
            "|",
            "-",
            ":",
            ".",
            " ",
            " ",
            " ",
            "  ",
            "\t",
            "1",
            "26",
            "4",
        )

    private fun randomName(random: Random): String =
        List(random.nextInt(1, 9)) { pieces.random(random) }.joinToString("")

    /** The rules as they were written before. */
    private object Reference {
        private const val WORDS =
            "8K|4K|UHD|QHD|FHD|HD|HQ|LQ|SD|HEVC|H\\.?26[45]|RAW|(?:2160|1440|1080|840|720|576|540|480|360|240)[PI]|" +
                "(?:25|30|50|60)FPS"
        private val quality = Regex("(?<![\\w+])(?:$WORDS)(?![\\w+])", RegexOption.IGNORE_CASE)
        private val emptyBrackets = Regex("[(\\[]\\s*[/|-]*\\s*[)\\]]")
        private val spaces = Regex("\\s+")
        private val edges = charArrayOf(' ', '-', '|', ':', '/')
        private val letters =
            ("ᴬᴮᴰᴱᴳᴴᴵᴶᴷᴸᴹᴺᴼᴾᴿᵀᵁⱽᵂ" + "ᵃᵇᶜᵈᵉᶠᵍʰⁱᶦʲᵏˡᵐⁿᵒᵖʳˢᵗᵘᵛʷˣʸᶻ")
                .zip("ABDEGHIJKLMNOPRTUVW" + "abcdefghiijklmnoprstuvwxyz")
                .toMap()
        private val digits = "⁰¹²³⁴⁵⁶⁷⁸⁹".zip("0123456789").toMap()
        private val raised = Regex("[${(letters.keys + digits.keys).joinToString("")}]+")

        private fun toPlain(text: String): String =
            raised.replace(text) { match ->
                if (match.value.all { it in digits }) {
                    match.value
                } else {
                    match.value.map { letters[it] ?: digits[it] ?: it }.joinToString("")
                }
            }

        fun parse(name: String): QualityParser.Result {
            val plain = toPlain(name)
            val found =
                quality
                    .findAll(plain)
                    .map { it.value.uppercase() }
                    .distinct()
                    .toList()
            val title =
                plain
                    .replace(quality, " ")
                    .replace(emptyBrackets, " ")
                    .replace(spaces, " ")
                    .trim(*edges)
            // The rank is unchanged code; taken from the parser so only the reading is compared.
            val rank = QualityParser.parse(name).rank
            val stem =
                title
                    .uppercase()
                    .replace('/', ' ')
                    .replace(spaces, " ")
                    .trim()
            return QualityParser.Result(title, stem, found.joinToString(" "), rank)
        }
    }
}
