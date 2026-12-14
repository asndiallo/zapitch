package app.zapitch.core

import app.cash.sqldelight.db.QueryResult
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProviderAccount
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first

/** A whole [Core] with its own database, whose providers answer unless their host is in [down]. */
internal class TestDevice(
    private val down: Set<String>,
) {
    val vault = MemoryVault()
    val guides = MemoryAddresses()
    val driver = memoryDriver()

    /** What the app writes with, for what only it would write. */
    val db = ZapitchDatabase(driver)
    val core =
        Core(
            Platform(
                database = driver,
                http =
                    HttpClient(
                        MockEngine { request ->
                            val host = request.url.host
                            if (host in down) respond("", HttpStatusCode.BadGateway) else respond(playlist(host))
                        },
                    ),
                vault = vault,
                guideAddresses = guides,
                pairedDevices = MemorySecret(),
                playbackSettings = FixedSettings(),
                pinHasher = PlainHasher(),
                io = Dispatchers.Default,
                clock = { 1_000_000L },
            ),
        )

    suspend fun add(
        host: String,
        profile: Profile? = null,
    ) = core.addSource(account(host), name = host, profile = profile?.id, firstProfileName = "Me")

    suspend fun profiles() = core.profiles.profiles().first()

    suspend fun sources() = core.sources.sources().first()

    suspend fun search(
        profile: Profile,
        text: String,
    ) = core
        .servicesFor(profile.id)
        .catalog
        .channels(ChannelQuery.Search(text))
        .first()

    suspend fun favorites(profile: Profile) =
        core
            .servicesFor(profile.id)
            .catalog
            .channels(ChannelQuery.Favorites)
            .first()
            .map { it.name }

    fun rows(sql: String): List<String> =
        driver
            .executeQuery(
                null,
                sql,
                { cursor ->
                    val rows = mutableListOf<String>()
                    while (cursor.next().value) rows += cursor.getString(0).orEmpty()
                    QueryResult.Value(rows.toList())
                },
                0,
            ).value

    fun ids() = rows("SELECT uid FROM profile ORDER BY id") + rows("SELECT uid FROM source ORDER BY id")

    fun close() {
        core.scope.cancel()
        driver.close()
    }
}

internal fun account(host: String) = ProviderAccount.M3u("http://$host/list.m3u")

private fun playlist(host: String) =
    """
    #EXTM3U
    #EXTINF:-1 group-title="US| News",Harbor of $host
    http://$host/1
    #EXTINF:-1 group-title="UK| News",Capital of $host
    http://$host/2
    """.trimIndent()
