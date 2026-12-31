package app.zapitch.domain.catalog

/**
 * Text as it's searched: lower case, and Latin letters without their accents, so "pokemon" finds "Pokémon" and "ete"
 * finds "ÉTÉ". SQLite's LIKE ignores case only in ASCII and keeps accents. A loop over characters rather than a regular
 * expression, since it runs for every programme of a guide.
 */
public object FoldedText {
    public fun of(text: String): String = StringBuilder(text.length).also { write(text, it) }.toString()

    /** Adds [text] to [folded], which a caller with many names uses again. */
    internal fun write(
        text: String,
        folded: StringBuilder,
    ) {
        for (char in text) {
            val lower = char.lowercaseChar()
            when {
                lower < FIRST_ACCENTED -> folded.append(lower)
                lower in COMBINING_ACCENTS -> Unit
                lower in LIGATURES -> folded.append(LIGATURES.getValue(lower))
                else -> folded.append(BASES[lower] ?: lower)
            }
        }
    }

    private const val FIRST_ACCENTED = 'À'
    private val COMBINING_ACCENTS = '̀'..'ͯ'

    /** Letters with accents, by the letter Unicode decomposes each into. */
    private val BASES: Map<Char, Char> =
        mapOf(
            'a' to "àáâãäåāăąǎǟǡǻȁȃȧ",
            'c' to "çćĉċč",
            'd' to "ďđð",
            'e' to "èéêëēĕėęěȅȇȩ",
            'g' to "ĝğġģǧǵ",
            'h' to "ĥȟħ",
            'i' to "ìíîïĩīĭįǐȉȋı",
            'j' to "ĵǰ",
            'k' to "ķǩ",
            'l' to "ĺļľŀł",
            'n' to "ñńņňǹ",
            'o' to "òóôõöōŏőơǒǫǭȍȏȫȭȯȱø",
            'r' to "ŕŗřȑȓ",
            's' to "śŝşšș",
            't' to "ţťț",
            'u' to "ùúûüũūŭůűųưǔǖǘǚǜȕȗ",
            'w' to "ŵ",
            'y' to "ýÿŷȳ",
            'z' to "źżž",
        ).flatMap { (base, accented) -> accented.map { it to base } }.toMap()

    /** Letters written as two where a keyboard has no key for them. */
    private val LIGATURES: Map<Char, String> = mapOf('ß' to "ss", 'æ' to "ae", 'œ' to "oe", 'þ' to "th")
}
