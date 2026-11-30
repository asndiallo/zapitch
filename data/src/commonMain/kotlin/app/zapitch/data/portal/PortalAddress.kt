package app.zapitch.data.portal

import app.zapitch.data.http.UrlCandidates
import app.zapitch.domain.model.ProviderException

internal object PortalAddress {
    private val page = Regex("/(c|portal\\.php|server/load\\.php)(/.*)?$", RegexOption.IGNORE_CASE)
    private val mac = Regex("([0-9A-F]{2}:){5}[0-9A-F]{2}")

    /** Portals are handed out as a page address, while their API lives at one of a few known paths. */
    fun endpoints(input: String): List<String> =
        UrlCandidates.of(input.substringBefore('?')).flatMap { url ->
            val root = url.trimEnd('/').replace(page, "")
            listOf("$root/portal.php", "$root/server/load.php", "$root/stalker_portal/server/load.php")
        }

    fun normalizeMac(input: String): String {
        val digits = input.filter(Char::isLetterOrDigit).uppercase()
        val normalized = digits.chunked(2).joinToString(":")
        if (!mac.matches(normalized)) throw ProviderException.InvalidLogin()
        return normalized
    }
}
