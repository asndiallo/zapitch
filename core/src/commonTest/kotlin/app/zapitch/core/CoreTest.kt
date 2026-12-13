package app.zapitch.core

import app.cash.sqldelight.db.SqlDriver
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.PinHasher
import app.zapitch.domain.port.PlaybackSettingsStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** An empty database in memory, made as the app makes it. */
expect fun memoryDriver(): SqlDriver

/** The shared wiring, built as a platform builds it, from signing in to browsing. */
class CoreTest {
    private val playlist =
        """
        #EXTM3U
        #EXTINF:-1 group-title="News",Harbor News
        http://tv.example/1
        #EXTINF:-1 group-title="News",Capital Desk
        http://tv.example/2
        """.trimIndent()

    private val vault = MemoryVault()
    private val driver = memoryDriver()
    private val core =
        Core(
            Platform(
                database = driver,
                http = HttpClient(MockEngine { respond(playlist) }),
                vault = vault,
                guideAddresses = MemoryAddresses(),
                pairedDevices = MemorySecret(),
                playbackSettings = FixedSettings(),
                pinHasher = PlainHasher(),
                io = Dispatchers.Default,
                clock = Clock { 1_000_000L },
            ),
        )

    @AfterTest
    fun close() {
        core.scope.cancel()
        driver.close()
    }

    @Test
    fun aSourceAddedThroughTheCoreCanBeBrowsed() =
        runTest {
            val account = ProviderAccount.M3u("http://tv.example/list.m3u")
            core.addSource(account, name = "Home", profile = null, firstProfileName = "Me")
            val profile =
                core.profiles
                    .profiles()
                    .first()
                    .single()
            assertEquals("Me", profile.name)
            assertEquals(account, vault.accounts[profile.sources.single()], "the login is kept in the platform's vault")
            val channels =
                core
                    .servicesFor(profile.id)
                    .catalog
                    .channels(ChannelQuery.Search("a"))
                    .first()
            assertEquals(setOf("Harbor News", "Capital Desk"), channels.map { it.name }.toSet())
        }
}
