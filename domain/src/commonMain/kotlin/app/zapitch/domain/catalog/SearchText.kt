package app.zapitch.domain.catalog

/**
 * A name as it's searched: [FoldedText] without its marks, so "spiderman" finds "Spider-Man" and "oceans" finds
 * "Ocean's". Marks become nothing rather than spaces: "spider man" still finds "spiderman", a word at a time.
 */
public object SearchText {
    public fun of(text: String): String = Writer().write(text)

    /** For many names one after another: only what it returns is new each time. */
    internal class Writer {
        private val folded = StringBuilder()
        private val searched = StringBuilder()

        fun write(text: String): String {
            folded.setLength(0)
            searched.setLength(0)
            FoldedText.write(text, folded)
            for (char in folded) {
                when {
                    char.isWhitespace() -> if (searched.isNotEmpty() && searched.last() != ' ') searched.append(' ')
                    !isMark(char) -> searched.append(char)
                }
            }
            if (searched.isNotEmpty() && searched.last() == ' ') searched.setLength(searched.length - 1)
            // A name such as "???" is still found by its marks.
            return if (searched.isEmpty()) folded.trim().toString() else searched.toString()
        }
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
