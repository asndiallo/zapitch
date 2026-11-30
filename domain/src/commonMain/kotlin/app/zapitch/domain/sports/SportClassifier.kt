package app.zapitch.domain.sports

import app.zapitch.domain.model.Sport

internal object SportClassifier {
    /** First match wins, so specific words come before ones shared by several sports. */
    private val rules: List<Pair<Sport, Regex>> =
        listOf(
            Sport.Fighting to
                "ufc|mma|boxing|wwe|wrestling|grappling|bjj|jiu.?jitsu|kickboxing|muay thai|bellator|fight night|karate|judo",
            Sport.Motorsport to
                "formula|f1|f2|f3|moto ?gp|moto[23]|nascar|indycar|rally|superbike|grand prix|racing|dirtvision",
            Sport.AmericanFootball to "nfl|ncaaf|cfl|college football|american football|super bowl|sunday ticket",
            Sport.Basketball to "w?nba|ncaa[bm]|basket(?:ball)?|euroleague|basketligaen",
            Sport.Hockey to "ice hockey|hockey|nhl|ahl|ohl|whl|qmjhl|echl|khl|shl|ishockey|jaakiekko|eishockey",
            Sport.Baseball to "mlb|milb|baseball",
            Sport.Tennis to "tennis|atp|wta|davis cup",
            Sport.Golf to "golf|pga|lpga|ryder cup",
            Sport.Rugby to "rugby|top 14|six nations|nrl",
            Sport.Cricket to "cricket|ipl|t20|odi",
            Sport.Other to
                "volleyball|handball|handboll|håndbold|snooker|darts|cycling|ski|skidskytte|biathlon|swimming|" +
                "gymnastics|" +
                "lacrosse|field hockey|softball|bob|luge|curling|athletics|bandy|floorball|innebandy",
            Sport.Soccer to
                "soccer|football|f[uú]tbol|futebol|fu(?:ss|ß)ball|voetbal|fotboll|fodbold|fotball|calcio|uefa|fifa|" +
                "champions league|europa league|premier league|epl|la ?liga|serie [abc]|bundesliga|ligue [12]|" +
                "eredivisie|mls|copa|rfef|primeira liga|superliga|super league|[a-z]*liga|fc|cf|afc|sc|united|real",
        ).map { (sport, words) -> sport to wordRegex(words) }

    // Nicknames appear without their league on general channels. Both sides must match, since many are shared.
    private val nba =
        teams(
            "76ers sixers bucks bulls cavaliers cavs celtics clippers grizzlies hawks heat hornets jazz kings knicks " +
                "lakers magic mavericks mavs nets nuggets pacers pelicans pistons raptors rockets spurs suns thunder " +
                "timberwolves wolves trailblazers blazers warriors wizards",
        )
    private val nfl =
        teams(
            "49ers bears bengals bills broncos browns buccaneers cardinals chargers chiefs colts commanders cowboys " +
                "dolphins eagles falcons giants jaguars jets lions packers panthers patriots raiders rams ravens " +
                "saints " +
                "seahawks steelers texans titans vikings",
        )

    fun classify(
        title: String,
        teams: List<String>,
        category: String,
    ): Sport =
        byWords(title)
            ?: byTeams(teams)
            ?: byWords(category).takeIf { teams.isNotEmpty() || it != Sport.Soccer }
            ?: Sport.Other

    private fun byWords(text: String): Sport? = rules.firstOrNull { (_, words) -> words.containsMatchIn(text) }?.first

    private fun byTeams(teams: List<String>): Sport? =
        when {
            teams.isEmpty() -> null
            teams.all { lastWord(it) in nba } -> Sport.Basketball
            teams.all { lastWord(it) in nfl } -> Sport.AmericanFootball
            else -> null
        }

    private fun lastWord(team: String): String = team.trim().lowercase().substringAfterLast(' ')

    private fun teams(names: String): Set<String> = names.split(' ').toSet()

    private fun wordRegex(words: String) = Regex("(?<![\\p{L}\\d])(?:$words)(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)
}
