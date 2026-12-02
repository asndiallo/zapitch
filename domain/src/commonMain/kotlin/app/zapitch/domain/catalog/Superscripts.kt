package app.zapitch.domain.catalog

/** Providers write quality in small raised letters, as in "ᴴᴰ", "ᴿᴬᵂ" or "⁶⁰ᶠᵖˢ". */
internal object Superscripts {
    private val letters: Map<Char, Char> =
        ("ᴬᴮᴰᴱᴳᴴᴵᴶᴷᴸᴹᴺᴼᴾᴿᵀᵁⱽᵂ" + "ᵃᵇᶜᵈᵉᶠᵍʰⁱᶦʲᵏˡᵐⁿᵒᵖʳˢᵗᵘᵛʷˣʸᶻ")
            .zip("ABDEGHIJKLMNOPRTUVW" + "abcdefghiijklmnoprstuvwxyz")
            .toMap()
    private val digits: Map<Char, Char> = "⁰¹²³⁴⁵⁶⁷⁸⁹".zip("0123456789").toMap()

    private fun isRaised(c: Char): Boolean = c in letters || c in digits

    /**
     * A raised number on its own marks another copy of a channel, so "SPORT ²" must not become "SPORT 2". Scanned by
     * hand, because it runs for every channel of a large download.
     */
    fun toPlain(text: String): String {
        if (text.none(::isRaised)) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            if (!isRaised(text[i])) {
                out.append(text[i++])
                continue
            }
            var end = i
            while (end < text.length && isRaised(text[end])) end++
            val onlyDigits = (i until end).all { text[it] in digits }
            for (k in i until end) out.append(if (onlyDigits) text[k] else letters[text[k]] ?: digits.getValue(text[k]))
            i = end
        }
        return out.toString()
    }
}
