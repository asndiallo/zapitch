package app.zapitch.domain.sports

/** Compares team names the way people do: "Brighton" is "Brighton & Hove Albion FC". */
public object TeamNames {
    private val dropped =
        setOf(
            "fc",
            "cf",
            "afc",
            "sc",
            "ac",
            "as",
            "ssc",
            "club",
            "the",
            "de",
            "cd",
            "ud",
            "if",
            "bk",
            "ik",
            "aif",
            "hk",
        )
    private val spelled = mapOf("man" to "manchester", "utd" to "united", "st" to "saint", "wolves" to "wolverhampton")

    /** A women's, youth or reserve side is another team, even with the same name. */
    private val otherSide = Regex("w|women|ladies|feminin\\w*|femenino|damer|u\\d{2}|[a-z]?u\\d{2}|ii|b")
    private val accents =
        "àáâãäåāçćčèéêëēěìíîïīłñńòóôõöøōřśšşùúûüūůýźżž"
            .zip("aaaaaaaccceeeeeeiiiiilnnooooooorsssuuuuuuyzzz")
            .toMap()
    private val separators = Regex("[^a-z0-9]+")

    public fun tokens(team: String): Set<String> {
        val words =
            team
                .lowercase()
                .replace("ß", "ss")
                .map { accents[it] ?: it }
                .joinToString("")
                .split(separators)
                .filter { it.isNotEmpty() }
        return words
            .map { spelled[it] ?: it }
            .filter { it !in dropped }
            .toSet()
            .ifEmpty { words.toSet() }
    }

    public fun same(
        first: Set<String>,
        second: Set<String>,
    ): Boolean {
        if (first.isEmpty() || second.isEmpty()) return false
        if (first.filter(otherSide::matches).toSet() != second.filter(otherSide::matches).toSet()) return false
        return first.containsAll(second) || second.containsAll(first)
    }

    public fun same(
        first: String,
        second: String,
    ): Boolean = same(tokens(first), tokens(second))
}
