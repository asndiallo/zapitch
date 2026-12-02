package app.zapitch.domain.sports

import app.zapitch.domain.catalog.Sections
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.Section
import app.zapitch.domain.model.SportsEvent

/** Reads what event channels show from their names. [nowEpochMillis] is when the names were loaded. */
public class EventParser(
    private val nowEpochMillis: Long,
) {
    private val times = EventTimes(nowEpochMillis)

    public fun parse(
        name: String,
        category: CatalogCategory,
    ): SportsEvent? = if (Sections.of(category.name) == Section.Sports) parseSports(name, category) else null

    /** [parse] for a [category] already known to be in Sports. */
    internal fun parseSports(
        name: String,
        category: CatalogCategory,
    ): SportsEvent? {
        // Every time has a digit, and without a time only "live" is shown. Most names stop here, sparing the regular
        // expressions below, which Android keeps native memory for on every match.
        if (name.none(Char::isDigit) && !name.contains("live", ignoreCase = true)) return null
        val country = countryPrefix.find(name)?.groupValues?.get(1) ?: category.group
        val zone = Countries.zoneOf(country) ?: Countries.zoneOf(category.group)
        val found = times.find(name, zone)
        val start = found?.time
        if (start != null && start.epochMillis !in relevant()) return null
        val label =
            status
                .find(name)
                ?.groupValues
                ?.get(1)
                ?.lowercase()
        val title = titleOf(found?.rest ?: name)
        val teams = teamsOf(title)
        if (title.count(Char::isLetter) < MIN_LETTERS) return null
        // Without a time, only a match that claims to be on now is worth showing.
        if (start == null && (label != "live" || teams.isEmpty())) return null
        val sport = SportClassifier.classify(name.substringBefore(BOILERPLATE), teams, category.name)
        return SportsEvent(title, teams, sport, start)
    }

    /** Old names linger for weeks, and placeholders are dated far ahead. */
    private fun relevant(): LongRange = nowEpochMillis - DAY_MILLIS..nowEpochMillis + MAX_AHEAD_DAYS * DAY_MILLIS

    /** The segment that names a match, or else the longest one left. */
    private fun titleOf(text: String): String {
        val segments =
            text
                .split('|')
                .map { it.replace(noise, " ").replace(spaces, " ").trim(*edges) }
                .filter { segment -> segment.isNotEmpty() && !junk.matches(segment) }
        val best = segments.firstOrNull { teamsOf(it).isNotEmpty() } ?: segments.maxByOrNull { it.length }
        return best?.let(::dropRepeat).orEmpty()
    }

    /** `A vs. B _ Cricket (A vs B)` says the same thing twice. */
    private fun dropRepeat(title: String): String =
        trailingBrackets
            .replace(title) {
                if (versus.containsMatchIn(it.value) &&
                    versus.containsMatchIn(title.substring(0, it.range.first))
                ) {
                    ""
                } else {
                    it.value
                }
            }.trim(*edges)

    private fun teamsOf(title: String): List<String> {
        val match = title.substringAfter(": ", title)
        val sides = match.split(versus, limit = 2)
        val pair = if (sides.size == 2) sides else match.replace(abbreviation, "").split(dash, limit = 2)
        if (pair.size != 2) return emptyList()
        return pair
            .map(::teamName)
            .takeIf { teams -> teams.all { it.count(Char::isLetter) >= 2 && it.length <= MAX_TEAM_LENGTH } }
            .orEmpty()
    }

    private fun teamName(text: String): String =
        text
            .replace(rank, "")
            .replace(abbreviation, "")
            .replace(afterTeam, "")
            .replace(leagueBefore, "")
            .replace(leagueAfter, "")
            .trim(*edges)

    private companion object {
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
        const val MAX_AHEAD_DAYS = 14
        const val MIN_LETTERS = 4
        const val MAX_TEAM_LENGTH = 40
        const val BOILERPLATE = "8K EXCLUSIVE"
        val ignoreCase = RegexOption.IGNORE_CASE
        val countryPrefix = Regex("^\\s*([A-Z]{2,3}) \\(")
        val status = Regex("^\\s*(live|next|ended|end)\\s*\\|", ignoreCase)
        val spaces = Regex("\\s+")
        val edges = charArrayOf(' ', '-', '|', ':', ',', '_', '–')

        /** Channel numbers, service names and leftovers of times. */
        val noise =
            Regex(
                "^\\s*(?:espn\\+?|fubo|dazn|max): |" +
                    "^\\s*[a-z0-9+ ]{0,14} ?\\d{1,3} ?[:-] |^\\s*(?:[a-z]{2,4} )?\\([^)]*\\d\\)\\s*|" +
                    ":[a-z0-9+ .]{2,22} \\d{1,3}\\s*$|" +
                    "\\b[a-z]{3} \\d{1,2} \\d{1,2}:\\d{2} ?[ap]m ?(?:et|pt|ct)?\\b|\\s@\\s*$|\\s@ (?=:)",
                ignoreCase,
            )
        val junk =
            Regex(
                "live|next|ended|end|all|8k exclusive|[a-z]{2,4}|[a-z]{2}: .*\\d+|\\d+|\\([^)]*\\)|(?:ppv|event).*\\d",
                ignoreCase,
            )
        val versus = Regex("\\s+(?:vs?\\.?|@|at)\\s+", ignoreCase)
        val dash = Regex("\\s+[-–]\\s+")
        val rank = Regex("^#\\d+ ")
        val abbreviation = Regex("\\b[A-Z]{3} - (?=[A-Z0-9])")
        const val LEAGUES =
            "premier league|la ?liga|bundesliga|serie [abc]|ligue [12]|champions league|europa league|" +
                "conference league|" +
                "fa cup|allsvenskan|eliteserien|superliga(?:en)?|eredivisie|metal ligaen|nhl|nba|nfl|" +
                "[1-3][aª]? rfef"
        val leagueBefore = Regex("^(?:$LEAGUES)\\s+(?=\\S)", ignoreCase)
        val leagueAfter = Regex("\\s+(?:$LEAGUES)$", ignoreCase)
        val afterTeam = Regex("\\s*(?:\\(.*|\\bJ\\d+$|\\bmatchweek.*|\\s{2,}.*)$", ignoreCase)
        val trailingBrackets = Regex("\\s*\\([^()]*\\)\\s*$")
    }
}
