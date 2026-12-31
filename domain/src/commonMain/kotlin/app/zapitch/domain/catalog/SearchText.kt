package app.zapitch.domain.catalog

/**
 * A name as it's searched: [FoldedText] without its marks, so "spiderman" finds "Spider-Man" and "oceans" finds
 * "Ocean's". Marks become nothing rather than spaces: "spider man" still finds "spiderman", a word at a time.
 */
public object SearchText {
    public fun of(text: String): String {
        val folded = FoldedText.of(text)
        val searched = StringBuilder(folded.length)
        for (char in folded) {
            when {
                char.isWhitespace() -> if (searched.isNotEmpty() && searched.last() != ' ') searched.append(' ')
                !isMark(char) -> searched.append(char)
            }
        }
        // A name such as "???" is still found by its marks.
        return searched.trimEnd().ifEmpty { folded.trim() }.toString()
    }

    private fun isMark(char: Char) = if (char < FIRST_NOT_ASCII) !char.isLetterOrDigit() else char.category in MARKS

    private const val FIRST_NOT_ASCII = '\u0080'
    private val MARKS =
        setOf(
            CharCategory.CONNECTOR_PUNCTUATION,
            CharCategory.DASH_PUNCTUATION,
            CharCategory.START_PUNCTUATION,
            CharCategory.END_PUNCTUATION,
            CharCategory.INITIAL_QUOTE_PUNCTUATION,
            CharCategory.FINAL_QUOTE_PUNCTUATION,
            CharCategory.OTHER_PUNCTUATION,
            CharCategory.MATH_SYMBOL,
            CharCategory.CURRENCY_SYMBOL,
            CharCategory.MODIFIER_SYMBOL,
            CharCategory.OTHER_SYMBOL,
            CharCategory.FORMAT,
        )
}
