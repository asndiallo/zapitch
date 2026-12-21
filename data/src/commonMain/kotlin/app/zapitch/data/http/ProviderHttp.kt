package app.zapitch.data.http

import app.zapitch.domain.model.ProviderException
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.utils.io.asSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.Source
import kotlinx.io.buffered
import kotlinx.serialization.SerializationException

/** Never lets transport errors escape: their messages contain the URL, and so the login. */
internal class ProviderHttp(
    private val client: HttpClient,
    private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun <T> get(
        url: String,
        configure: HttpRequestBuilder.() -> Unit = {},
        read: (Source) -> T,
    ): T =
        withContext(ioDispatcher) {
            try {
                client.prepareGet(url, configure).execute { response ->
                    if (response.status in rejected) throw ProviderException.InvalidLogin()
                    if (!response.status.isSuccess()) throw ProviderException.Unreachable()
                    response.bodyAsChannel().asSource().buffered().use { body ->
                        // A router or filter blocking the server answers with its own page, and a success status.
                        if (body.startsLikeWebPage()) throw ProviderException.WebPage()
                        read(body)
                    }
                }
            } catch (_: SerializationException) {
                throw ProviderException.UnexpectedResponse()
            } catch (_: IOException) {
                throw ProviderException.Unreachable()
            }
        }

    private companion object {
        val rejected = setOf(HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden)
    }
}
