package app.zapitch.tv.platform

import app.zapitch.domain.model.ProviderAccount
import org.json.JSONArray

/** Saved form of an account: its kind followed by its fields. */
internal object AccountCodec {
    private const val XTREAM = "xtream"
    private const val M3U = "m3u"
    private const val PORTAL = "portal"

    fun encode(account: ProviderAccount): String =
        JSONArray(
            when (account) {
                is ProviderAccount.Xtream -> listOf(XTREAM, account.baseUrl, account.username, account.password)
                is ProviderAccount.M3u -> listOf(M3U, account.url)
                is ProviderAccount.Portal -> listOf(PORTAL, account.url, account.mac)
            },
        ).toString()

    /** Throws [org.json.JSONException] when [text] is damaged. */
    fun decode(text: String): ProviderAccount? {
        val fields = JSONArray(text)
        return when (fields.getString(0)) {
            XTREAM -> ProviderAccount.Xtream(fields.getString(1), fields.getString(2), fields.getString(3))
            M3U -> ProviderAccount.M3u(fields.getString(1))
            PORTAL -> ProviderAccount.Portal(fields.getString(1), fields.getString(2))
            else -> null
        }
    }
}
