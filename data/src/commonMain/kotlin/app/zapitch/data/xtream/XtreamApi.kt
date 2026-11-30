package app.zapitch.data.xtream

import app.zapitch.data.http.ProviderHttp
import app.zapitch.domain.model.ProviderAccount.Xtream
import io.ktor.client.request.parameter
import io.ktor.http.encodeURLPathPart
import kotlinx.io.Source

/** Requests every part of an Xtream server shares. */
internal class XtreamApi(
    private val http: ProviderHttp,
) {
    suspend fun <T> request(
        account: Xtream,
        action: String?,
        vararg parameters: Pair<String, String>,
        read: (Source) -> T,
    ): T =
        http.get(
            url = "${account.baseUrl}/player_api.php",
            configure = {
                parameter("username", account.username)
                parameter("password", account.password)
                action?.let { parameter("action", it) }
                parameters.forEach { (name, value) -> parameter(name, value) }
            },
            read = read,
        )

    fun streamUrl(
        account: Xtream,
        folder: String,
        file: String,
    ): String {
        val username = account.username.encodeURLPathPart()
        val password = account.password.encodeURLPathPart()
        return "${account.baseUrl}/$folder/$username/$password/$file"
    }
}
