package app.zapitch.domain.catalog

import app.zapitch.domain.model.Section

public object Sections {
    private val words =
        listOf(
            "(?:euro|e|de|di|omni|multi|moto|tele)?sport\\w*|deportes?",
            "football|f[uú]tbol|futebol|fu(?:ss|ß)ball|voetbal|fotboll|fodbold|calcio|soccer",
            "basket(?:ball)?|hockey|tennis|golf|cricket|rugby|handball|volley ?ball|cycling|olympics?",
            "boxing|mma|ufc|wwe|fite|f1|formula|motogp|nascar|racing",
            "w?nba|nfl|nhl|milb|mlb|mls|ncaa|ohl|ahl|whl|qmjhl",
            "espn\\+?|dazn|bein|fifa\\+?|uefa",
            "la ?liga|liga|ligue|bundesliga|eredivisie|leagues?|cup",
            "ppv|events?",
        ).joinToString("|")

    // Unlike \b, this also treats "_" as a boundary and accented letters as letters.
    private val sports = Regex("(?<![\\p{L}\\d])(?:$words)(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)

    public fun of(categoryName: String): Section =
        if (sports.containsMatchIn(Superscripts.toPlain(categoryName))) Section.Sports else Section.LiveTv
}
