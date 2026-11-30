package app.zapitch.data.http

import app.zapitch.domain.model.ProviderException
import io.ktor.http.Url

internal object UrlCandidates {
    private val scheme = Regex("^([a-z][a-z0-9+.-]*)://", RegexOption.IGNORE_CASE)

    /** URLs to try in order. HTTPS is preferred when the user didn't give a scheme. */
    fun of(input: String): List<String> {
        val trimmed = input.trim()
        val given =
            scheme
                .find(trimmed)
                ?.groupValues
                ?.get(1)
                ?.lowercase()
        if (trimmed.isEmpty() || trimmed.any(Char::isWhitespace)) throw ProviderException.InvalidAddress()
        if (given != null && given !in setOf("http", "https")) throw ProviderException.InvalidAddress()
        val urls = if (given != null) listOf(trimmed) else listOf("https://$trimmed", "http://$trimmed")
        return urls.onEach(::requireHost)
    }

    private fun requireHost(url: String) {
        val host = url.substringAfter("://").substringBefore('/').substringBefore('?')
        val valid =
            host.isNotEmpty() && !host.endsWith(':') && runCatching { Url(url).host }.getOrNull() == hostName(host)
        if (!valid) throw ProviderException.InvalidAddress()
    }

    private fun hostName(authority: String): String = Url("http://$authority").host
}

/** Tries each candidate, but stops at once when a server answers that the login is wrong. */
internal suspend fun <T : Any> firstReachable(
    candidates: List<String>,
    attempt: suspend (String) -> T,
): T {
    var failure: ProviderException = ProviderException.Unreachable()
    for (candidate in candidates) {
        try {
            return attempt(candidate)
        } catch (e: ProviderException) {
            if (e is ProviderException.InvalidLogin || e is ProviderException.Inactive) throw e
            failure = e
        }
    }
    throw failure
}
