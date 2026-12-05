package app.zapitch.data

import app.zapitch.data.provider.Providers
import app.zapitch.domain.model.ProviderAccount
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Reads a whole playlist from disk, when `scripts/measure-playlist.sh` names one, and reports the time and memory it
 * took. Builds don't fetch it: public lists change daily and would fail for reasons that aren't ours.
 */
class PlaylistAtSizeTest {
    @Test
    fun readsAWholePlaylist() {
        val file = System.getenv("ZAPITCH_PLAYLIST")?.let(::File) ?: return
        val bytes = file.readBytes()
        val runtime = Runtime.getRuntime()
        repeat(ROUNDS) { round ->
            System.gc()
            val before = runtime.totalMemory() - runtime.freeMemory()
            var count = 0
            val started = System.nanoTime()
            runBlocking {
                Providers(HttpClient(MockEngine { respond(bytes) }), Dispatchers.Default)
                    .load(ProviderAccount.M3u("http://tv.example/list.m3u")) { count += it.size }
            }
            val millis = (System.nanoTime() - started) / 1_000_000
            val used = (runtime.totalMemory() - runtime.freeMemory() - before) / 1_048_576
            println("round ${round + 1}: $count channels in $millis ms, about $used MB allocated")
            assertTrue(count > 0)
        }
    }

    private companion object {
        const val ROUNDS = 3
    }
}
