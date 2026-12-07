package app.zapitch.core

import app.zapitch.domain.model.ProviderAccount
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * How logins and guide addresses are kept as text, the same on every platform: a JSON array, a login's kind followed by
 * its fields. Each platform encrypts the text its own way.
 */
public object StoredText {
    private const val XTREAM = "xtream"
    private const val M3U = "m3u"
    private const val PORTAL = "portal"

    private val strings = ListSerializer(String.serializer())

    public fun of(account: ProviderAccount): String =
        Json.encodeToString(
            strings,
            when (account) {
                is ProviderAccount.Xtream -> listOf(XTREAM, account.baseUrl, account.username, account.password)
                is ProviderAccount.M3u -> listOf(M3U, account.url)
                is ProviderAccount.Portal -> listOf(PORTAL, account.url, account.mac)
            },
        )

    /** Null when [text] is damaged or of a kind this version doesn't know, which means signing in again. */
    public fun account(text: String): ProviderAccount? {
        val fields = list(text) ?: return null
        return when (fields.firstOrNull()) {
            XTREAM -> if (fields.size == 4) ProviderAccount.Xtream(fields[1], fields[2], fields[3]) else null
            M3U -> if (fields.size == 2) ProviderAccount.M3u(fields[1]) else null
            PORTAL -> if (fields.size == 3) ProviderAccount.Portal(fields[1], fields[2]) else null
            else -> null
        }
    }

    public fun of(addresses: List<String>): String = Json.encodeToString(strings, addresses)

    /** Empty when [text] is damaged. */
    public fun addresses(text: String): List<String> = list(text).orEmpty()

    private fun list(text: String): List<String>? =
        try {
            Json.decodeFromString(strings, text)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
}
