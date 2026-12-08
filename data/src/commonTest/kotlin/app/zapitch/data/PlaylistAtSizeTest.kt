package app.zapitch.data

import app.zapitch.data.provider.Providers
import app.zapitch.domain.model.ProviderAccount
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.TimeSource

/**
 * Reads a whole playlist from disk, when `scripts/measure-playlist.sh` names one, and reports the time and memory it
 * took on this platform. Builds don't fetch it: public lists change daily and would fail for reasons that aren't ours.
 */
class PlaylistAtSizeTest {
    @Test
    fun readsAWholePlaylist() {
        val path = environment("ZAPITCH_PLAYLIST") ?: return
        val bytes = SystemFileSystem.source(Path(path)).buffered().use { it.readByteArray() }
        repeat(ROUNDS) { round ->
            val before = memoryInUse(collect = true)
            var count = 0
            val started = TimeSource.Monotonic.markNow()
            runBlocking {
                Providers(HttpClient(MockEngine { respond(bytes) }), Dispatchers.Default)
                    .load(ProviderAccount.M3u("http://tv.example/list.m3u")) { count += it.size }
            }
            val millis = started.elapsedNow().inWholeMilliseconds
            val used = (memoryInUse(collect = false) - before) / 1_048_576
            println("round ${round + 1}: $count channels in $millis ms, about $used MB $MEMORY_MEASURE")
            assertTrue(count > 0)
        }
    }

    private companion object {
        const val ROUNDS = 3
    }
}
