package app.zapitch.data.provider

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Picture addresses as providers give them. */
internal object ProviderImages {
    private const val TMDB_ORIGINAL = "https://image.tmdb.org/t/p/original/"
    private const val TMDB_SCREEN = "https://image.tmdb.org/t/p/w1280/"

    /** The first web address in [element], which providers send as text or as a list that may start empty. */
    fun firstOf(element: JsonElement?): String? {
        val candidates = if (element is JsonArray) element else listOfNotNull(element)
        return candidates.firstNotNullOfOrNull { web((it as? JsonPrimitive)?.contentOrNull) }
    }

    /** A web address, or null for anything else, such as a path on a server we don't know. */
    fun web(text: String?): String? = text?.trim()?.takeIf { it.startsWith("http") }

    /** TMDB's original pictures can be several megabytes, and a TV screen shows no more than this size. */
    fun screenSized(url: String): String =
        if (url.startsWith(TMDB_ORIGINAL)) TMDB_SCREEN + url.removePrefix(TMDB_ORIGINAL) else url
}
