package app.zapitch.presentation

import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.CatalogWriter
import app.zapitch.domain.usecase.RefreshSource
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.test.runTest
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals

internal class RefreshSourceTest {
    private val world = FakeWorld()

    /**
     * Sorting a large provider's channels takes seconds on a TV. Run on the caller's thread, which is the one that
     * answers the remote, it got the app closed as not responding, again at every start.
     */
    @Test
    fun sortsChannelsAwayFromTheCallersThread() =
        runTest {
            val compute = Executors.newSingleThreadExecutor { Thread(it, "compute") }.asCoroutineDispatcher()
            var sortedOn: String? = null
            val writer =
                object : CatalogWriter by world.catalog {
                    override suspend fun replace(
                        source: SourceId,
                        categories: List<CatalogCategory>,
                        channels: List<CatalogChannel>,
                        atEpochMillis: Long,
                    ) {
                        sortedOn = Thread.currentThread().name
                        world.catalog.replace(source, categories, channels, atEpochMillis)
                    }
                }
            world.vault.save(testSource, testAccount)
            compute.use {
                RefreshSource(
                    world.provider,
                    writer,
                    world.vault,
                    world.clock,
                    computeDispatcher = it,
                )(testSource)
            }
            assertEquals("compute", sortedOn)
        }
}
