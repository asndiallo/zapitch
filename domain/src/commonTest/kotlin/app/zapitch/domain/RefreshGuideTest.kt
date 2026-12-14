package app.zapitch.domain

import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.GuideWriter
import app.zapitch.domain.usecase.RefreshGuide
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RefreshGuideTest {
    private val source = SourceId(1)
    private val now = 1_000_000_000L

    private class Writer(
        private val wanted: Set<String> = setOf("a", "b", "c"),
    ) : GuideWriter {
        val added = mutableListOf<CatalogProgramme>()
        var finished = false

        override suspend fun loadedAt(source: SourceId) = 0L

        override fun toLoad() = flowOf(emptySet<SourceId>())

        override suspend fun wantedIds(source: SourceId) = wanted

        override suspend fun begin(source: SourceId) = added.clear()

        override fun add(
            source: SourceId,
            programmes: List<CatalogProgramme>,
        ) {
            added += programmes
        }

        override suspend fun finish(
            source: SourceId,
            atEpochMillis: Long,
        ) {
            finished = true
        }
    }

    private class Addresses(
        var list: List<String>,
    ) : GuideAddresses {
        override suspend fun of(source: SourceId) = list

        override suspend fun save(
            source: SourceId,
            addresses: List<String>,
        ) {
            list = addresses
        }

        override suspend fun remove(source: SourceId) {
            list = emptyList()
        }
    }

    private val vault =
        object : AccountVault {
            override suspend fun load(source: SourceId) = ProviderAccount.M3u("redacted")

            override suspend fun save(
                source: SourceId,
                account: ProviderAccount,
            ) = Unit

            override suspend fun remove(source: SourceId) = Unit
        }

    private fun on(
        id: String,
        title: String,
    ) = CatalogProgramme(id, Programme(title, null, now, now + 60_000))

    private fun refresh(
        writer: Writer,
        own: List<CatalogProgramme>,
        extras: Map<String, List<CatalogProgramme>?>,
    ) = RefreshGuide(
        provider = { _, onBatch -> onBatch(own) },
        writer = writer,
        vault = vault,
        clock = { now },
        addresses = Addresses(extras.keys.toList()),
        xmltv = { address, onBatch -> onBatch(extras.getValue(address) ?: throw ProviderException.Unreachable()) },
    )

    /** Another device can change them while the guide is on its way. */
    @Test
    fun aGuideWhoseAddressesChangedMeanwhileIsLoadedAgain() =
        runTest {
            val writer = Writer()
            val addresses = Addresses(listOf("old"))
            val asked = mutableListOf<String>()
            RefreshGuide(
                provider = { _, _ -> },
                writer = writer,
                vault = vault,
                clock = { now },
                addresses = addresses,
                xmltv = { address, onBatch ->
                    asked += address
                    addresses.list = listOf("new")
                    onBatch(listOf(on("a", address)))
                },
            ).all(setOf(source))
            assertEquals(listOf("old", "new"), asked)
            assertEquals(listOf("new"), writer.added.map { it.programme.title })
        }

    @Test
    fun addedGuidesFillInTheChannelsTheProvidersLacksEachFromTheFirstThatHasIt() =
        runTest {
            val writer = Writer()
            val extras =
                mapOf(
                    "first" to listOf(on("a", "Not wanted: the provider has a"), on("b", "B from first")),
                    "second" to listOf(on("b", "Not wanted: first has b"), on("c", "C from second")),
                )
            refresh(writer, own = listOf(on("a", "A from provider")), extras).all(setOf(source))
            assertEquals(
                listOf("A from provider", "B from first", "C from second"),
                writer.added.map { it.programme.title },
            )
            assertEquals(true, writer.finished)
        }

    @Test
    fun aFailingAddedGuideIsReportedWithoutHoldingBackTheRest() =
        runTest {
            val writer = Writer()
            val extras = mapOf("broken" to null, "good" to listOf(on("b", "B")))
            assertFailsWith<ProviderException.Unreachable> {
                refresh(writer, own = listOf(on("a", "A")), extras).all(setOf(source))
            }
            assertEquals(listOf("A", "B"), writer.added.map { it.programme.title })
            assertEquals(true, writer.finished)
        }

    /** As when a source came from another device: its guide would count as fresh for hours, with nothing in it. */
    @Test
    fun beforeASourceHasChannelsItsGuideWaits() =
        runTest {
            val writer = Writer(wanted = emptySet())
            refresh(writer, own = listOf(on("a", "A")), emptyMap()).all(setOf(source))
            assertEquals(false, writer.finished)
        }

    @Test
    fun whenNothingArrivesTheGuideFromBeforeIsKept() =
        runTest {
            val writer = Writer()
            assertFailsWith<ProviderException.Unreachable> {
                refresh(writer, own = emptyList(), mapOf("broken" to null)).all(setOf(source))
            }
            assertEquals(false, writer.finished)
        }
}
