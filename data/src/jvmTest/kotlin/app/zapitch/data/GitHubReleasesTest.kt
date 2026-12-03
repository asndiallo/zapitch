package app.zapitch.data

import app.zapitch.data.update.GitHubReleases
import app.zapitch.domain.model.ReleaseFile
import app.zapitch.domain.model.UpdateException
import app.zapitch.domain.model.VersionName
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class GitHubReleasesTest {
    private val api = "https://api.github.com/repos/owner/zapitch"
    private val sha = "a".repeat(64)
    private val requested = mutableListOf<String>()

    private fun releases(
        status: HttpStatusCode = HttpStatusCode.OK,
        checksum: String = "$sha  zapitch-0.4.0.apk\n",
        body: () -> String,
    ) = GitHubReleases(
        HttpClient(
            MockEngine { request ->
                requested += request.url.toString()
                assertEquals("Zapitch", request.headers["User-Agent"])
                if (request.url.encodedPath.endsWith(".sha256")) respond(checksum) else respond(body(), status)
            },
        ),
        api,
        Dispatchers.Unconfined,
    )

    private fun release(
        tag: String = "v0.4.0",
        digest: String? = "\"sha256:$sha\"",
        url: String = "https://github.com/owner/zapitch/releases/download/v0.4.0/zapitch-0.4.0.apk",
        notes: String = "Updates, and a fix.\\nOn two lines.\\n\\n## Added\\n\\n- Something",
    ) = """
        {"tag_name":"$tag","draft":false,"prerelease":false,"body":"$notes","assets":[
          {"name":"zapitch-0.4.0.apk","size":6200000,"browser_download_url":"$url","digest":$digest},
          {"name":"zapitch-0.4.0.apk.sha256","size":84,
           "browser_download_url":"https://github.com/owner/zapitch/releases/download/v0.4.0/zapitch-0.4.0.apk.sha256"}
        ]}
        """.trimIndent()

    @Test
    fun readsTheLatestRelease() =
        runTest {
            val latest = releases { release() }.latest()!!
            assertEquals(VersionName.parse("0.4.0"), latest.version)
            assertEquals("Updates, and a fix. On two lines.", latest.summary)
            assertEquals(
                ReleaseFile(
                    "https://github.com/owner/zapitch/releases/download/v0.4.0/zapitch-0.4.0.apk",
                    6200000,
                    sha,
                ),
                latest.apk,
            )
            assertEquals(listOf("$api/releases/latest"), requested)
        }

    @Test
    fun readsThePublishedChecksumWhenGitHubHasNoDigest() =
        runTest {
            assertEquals(sha, releases { release(digest = "null") }.latest()!!.apk.sha256)
            assertEquals(
                sha,
                releases(checksum = "${sha.uppercase()}  x") { release(digest = "null") }.latest()!!.apk.sha256,
            )
        }

    @Test
    fun noReleaseYetIsNoUpdate() =
        runTest {
            assertNull(releases(HttpStatusCode.NotFound) { "{}" }.latest())
        }

    @Test
    fun aReleaseWithoutItsApkOrWithAnOddTagIsNoUpdate() =
        runTest {
            assertNull(releases { release(tag = "v0.5.0") }.latest())
            assertNull(releases { release(tag = "nightly") }.latest())
        }

    @Test
    fun refusesAReleaseThatCannotBeChecked() =
        runTest {
            assertFailsWith<UpdateException.UnexpectedResponse> {
                releases {
                    release(
                        digest = "\"sha256:short\"",
                    )
                }.latest()
            }
            assertFailsWith<UpdateException.UnexpectedResponse> {
                releases(checksum = "not a checksum") { release(digest = "null") }.latest()
            }
            assertFailsWith<UpdateException.UnexpectedResponse> {
                releases { release(url = "http://github.com/zapitch-0.4.0.apk") }.latest()
            }
            assertFailsWith<UpdateException.UnexpectedResponse> { releases { "<html>" }.latest() }
        }

    @Test
    fun aRefusedRequestIsUnreachable() =
        runTest {
            // GitHub answers 403 when a network has asked too often.
            assertFailsWith<UpdateException.Unreachable> { releases(HttpStatusCode.Forbidden) { "{}" }.latest() }
        }

    @Test
    fun notesWithoutASummaryHaveNone() =
        runTest {
            assertEquals("", releases { release(notes = "## Added\\n\\n- Something") }.latest()!!.summary)
            assertEquals("", releases { release(notes = "") }.latest()!!.summary)
        }
}
