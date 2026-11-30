package app.zapitch.data.xtream

import app.zapitch.data.http.UrlCandidates

internal object ServerAddress {
    private val endpoint = Regex("/(player_api|get|xmltv)\\.php.*$", RegexOption.IGNORE_CASE)

    /** Base URLs to try, accepting a pasted link to any Xtream endpoint. */
    fun candidates(input: String): List<String> =
        UrlCandidates.of(input.substringBefore('?')).map { it.replace(endpoint, "").trimEnd('/') }
}
