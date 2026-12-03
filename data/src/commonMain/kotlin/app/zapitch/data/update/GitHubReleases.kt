package app.zapitch.data.update

import app.zapitch.domain.model.AppRelease
import app.zapitch.domain.model.ReleaseFile
import app.zapitch.domain.model.UpdateException
import app.zapitch.domain.model.VersionName
import app.zapitch.domain.port.ReleaseSource
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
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
import kotlinx.io.readString
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.io.decodeFromSource

/**
 * Reads the latest release from GitHub's API, which leaves out drafts and pre-releases. [releases] is the repository's
 * API address, such as https://api.github.com/repos/owner/name.
 */
@OptIn(ExperimentalSerializationApi::class)
public class GitHubReleases(
    private val client: HttpClient,
    private val releases: String,
    private val io: CoroutineDispatcher,
) : ReleaseSource {
    // A release served over HTTPS can't point at a file anyone on the network could swap.
    private val secure = releases.startsWith("https://")

    override suspend fun latest(): AppRelease? {
        val release = get("$releases/releases/latest") { json.decodeFromSource<Release>(it) } ?: return null
        val version = VersionName.parse(release.tag) ?: return null
        val apk = release.assets.firstOrNull { it.name == "zapitch-$version.apk" } ?: return null
        if (secure && !apk.url.startsWith("https://")) throw UpdateException.UnexpectedResponse()
        val sha256 = apk.digest?.removePrefix("sha256:") ?: published(release, apk)
        if (!sha256.isSha256()) throw UpdateException.UnexpectedResponse()
        return AppRelease(version, summary(release.notes), ReleaseFile(apk.url, apk.size, sha256))
    }

    /** For releases from before GitHub kept a digest of each file: the checksum file published beside it. */
    private suspend fun published(
        release: Release,
        apk: Asset,
    ): String {
        val file =
            release.assets.firstOrNull { it.name == "${apk.name}.sha256" } ?: throw UpdateException.UnexpectedResponse()
        if (file.size > MAX_CHECKSUM_BYTES) throw UpdateException.UnexpectedResponse()
        val text = get(file.url, accept = null) { it.readString() } ?: throw UpdateException.UnexpectedResponse()
        return text.trim().substringBefore(' ').lowercase()
    }

    /** Null when there's nothing there, such as a project without releases yet. */
    private suspend fun <T> get(
        url: String,
        accept: String? = API_TYPE,
        read: (Source) -> T,
    ): T? =
        withContext(io) {
            try {
                client.prepareGet(url) { headers(accept) }.execute { response ->
                    if (response.status == HttpStatusCode.NotFound) return@execute null
                    if (!response.status.isSuccess()) throw UpdateException.Unreachable()
                    response
                        .bodyAsChannel()
                        .asSource()
                        .buffered()
                        .use(read)
                }
            } catch (_: SerializationException) {
                throw UpdateException.UnexpectedResponse()
            } catch (_: IllegalArgumentException) {
                throw UpdateException.UnexpectedResponse()
            } catch (_: IOException) {
                throw UpdateException.Unreachable()
            }
        }

    private fun HttpRequestBuilder.headers(accept: String?) {
        accept?.let { header("Accept", it) }
        // GitHub refuses requests without one. It names the app and nothing about the person.
        header("User-Agent", "Zapitch")
    }

    @Serializable
    private class Release(
        @SerialName("tag_name") val tag: String,
        @SerialName("body") val notes: String? = null,
        val assets: List<Asset> = emptyList(),
    )

    @Serializable
    private class Asset(
        val name: String,
        val size: Long,
        @SerialName("browser_download_url") val url: String,
        val digest: String? = null,
    )

    private companion object {
        const val API_TYPE = "application/vnd.github+json"
        const val MAX_CHECKSUM_BYTES = 1024L
        const val MAX_SUMMARY = 300

        val json = Json { ignoreUnknownKeys = true }

        fun String.isSha256() = length == 64 && all { it in '0'..'9' || it in 'a'..'f' }

        /** The notes start with a sentence about the release, before the first heading. */
        fun summary(notes: String?): String =
            notes
                .orEmpty()
                .lineSequence()
                .map(String::trim)
                .dropWhile(String::isEmpty)
                .takeWhile { it.isNotEmpty() && !it.startsWith("#") }
                .joinToString(" ")
                .take(MAX_SUMMARY)
    }
}
