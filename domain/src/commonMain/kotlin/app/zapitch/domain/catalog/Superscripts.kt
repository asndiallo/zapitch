package app.zapitch.domain.catalog

/** Providers write quality in small raised letters, as in "ᴴᴰ", "ᴿᴬᵂ" or "⁶⁰ᶠᵖˢ". */
internal object Superscripts {
    private val letters: Map<Char, Char> =
        ("ᴬᴮᴰᴱᴳᴴᴵᴶᴷᴸᴹᴺᴼᴾᴿᵀᵁⱽᵂ" + "ᵃᵇᶜᵈᵉᶠᵍʰⁱᶦʲᵏˡᵐⁿᵒᵖʳˢᵗᵘᵛʷˣʸᶻ")
            .zip("ABDEGHIJKLMNOPRTUVW" + "abcdefghiijklmnoprstuvwxyz")
            .toMap()
    private val digits: Map<Char, Char> = "⁰¹²³⁴⁵⁶⁷⁸⁹".zip("0123456789").toMap()
    private val run = Regex("[${(letters.keys + digits.keys).joinToString("")}]+")

    /** A raised number on its own marks another copy of a channel, so "SPORT ²" must not become "SPORT 2". */
    fun toPlain(text: String): String =
        run.replace(text) { match ->
            if (match.value.all { it in digits }) {
                match.value
            } else {
                match.value.map { letters[it] ?: digits[it] ?: it }.joinToString("")
            }
        }
}
