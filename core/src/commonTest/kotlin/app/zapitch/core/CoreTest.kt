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
    private class Vault : AccountVault {
        val accounts = mutableMapOf<SourceId, ProviderAccount>()

        override suspend fun load(source: SourceId) = accounts[source]

        override suspend fun save(
            source: SourceId,
            account: ProviderAccount,
        ) {
            accounts[source] = account
        }

        override suspend fun remove(source: SourceId) {
            accounts -= source
        }
    }

    private class Addresses : GuideAddresses {
        override suspend fun of(source: SourceId) = emptyList<String>()

        override suspend fun save(
            source: SourceId,
            addresses: List<String>,
        ) = Unit

        override suspend fun remove(source: SourceId) = Unit
    }

    private class Settings : PlaybackSettingsStore {
        override val settings: StateFlow<PlaybackSettings> = MutableStateFlow(PlaybackSettings())

        override fun update(settings: PlaybackSettings) = Unit
    }

    private class Hasher : PinHasher {
        override fun newSalt() = ByteArray(16)

        override fun hash(
            pin: String,
            salt: ByteArray,
        ) = pin.encodeToByteArray()
    }

    private val playlist =
        """
        #EXTM3U
        #EXTINF:-1 group-title="News",Harbor News
        http://tv.example/1
        #EXTINF:-1 group-title="News",Capital Desk
        http://tv.example/2
        """.trimIndent()

    private val vault = Vault()
    private val driver = memoryDriver()
    private val core =
        Core(
            Platform(
                database = driver,
                http = HttpClient(MockEngine { respond(playlist) }),
                vault = vault,
                guideAddresses = Addresses(),
                playbackSettings = Settings(),
                pinHasher = Hasher(),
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
