package app.zapitch.presentation

import app.zapitch.domain.catalog.Schedule
import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.GuideDownload
import app.zapitch.domain.model.LivePause
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Station
import app.zapitch.domain.model.WhileBrowsing
import app.zapitch.domain.port.GuideWriter
import app.zapitch.domain.usecase.LargeWork
import app.zapitch.domain.usecase.RefreshGuide
import app.zapitch.domain.usecase.ToggleFavorite
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.guide.GuideCursor
import app.zapitch.presentation.guide.GuideDownloads
import app.zapitch.presentation.guide.GuideTab
import app.zapitch.presentation.guide.GuideViewModel
import app.zapitch.presentation.guide.NowNext
import app.zapitch.presentation.library.LibraryViewModel
import app.zapitch.presentation.settings.SettingsViewModel
import app.zapitch.presentation.source.ChannelDownloads
import app.zapitch.presentation.source.LoadArrivals
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

internal class GuideTest : ViewModelTest() {
    private val minute = 60_000L
    private val halfHour = 30 * minute

    /** 20:10, if the day started at half hour 0. */
    private val now = 40 * halfHour + 10 * minute

    private fun programme(
        title: String,
        start: Int,
        halfHours: Int,
    ) = Programme(title, null, start * halfHour, (start + halfHours) * halfHour)

    private val evening = listOf(programme("News", 40, 1), programme("Film", 41, 4), programme("Late", 46, 2))

    private val world = FakeWorld((1L..80L).map { testChannel(it).copy(guideId = "c$it") })

    init {
        world.now = now
    }

    private class FakeGuideWriter : GuideWriter {
        var loadedAt = 0L
        var finished = 0
        val toLoad = MutableStateFlow(emptySet<SourceId>())

        override fun toLoad() = toLoad

        override suspend fun loadedAt(source: SourceId) = loadedAt

        override suspend fun wantedIds(source: SourceId) = setOf("c1")

        override suspend fun begin(source: SourceId) = Unit

        override fun add(
            source: SourceId,
            programmes: List<CatalogProgramme>,
        ) = Unit

        override suspend fun finish(
            source: SourceId,
            atEpochMillis: Long,
        ) {
            loadedAt = atEpochMillis
            finished++
        }
    }

    private val writer = FakeGuideWriter()

    private fun TestScope.downloads() =
        GuideDownloads(
            RefreshGuide({ _, _ -> }, writer, world.vault, world.clock, world.guideAddresses, { _, _ -> }),
            world.settings,
            backgroundScope,
        )

    private fun <T> TestScope.watch(state: StateFlow<T>) {
        backgroundScope.launch { state.collect {} }
        runCurrent()
    }

    private fun TestScope.guide(): GuideViewModel =
        GuideViewModel(
            setOf(testSource),
            world.observeStations,
            world.guide,
            downloads(),
            world.clock,
            world.reminders,
            zone = { TimeZone.UTC },
        ).also { watch(it.state) }

    @Test
    fun jumpsToTheSameTimeOnEachDayTheGuideReaches() =
        test {
            val day = 48
            val tomorrow = listOf(programme("Tomorrow's news", 40 + day, 1), programme("Tomorrow's film", 41 + day, 4))
            val after = listOf(programme("Sunday film", 40 + 2 * day, 2))
            world.guide.programmes.value = mapOf("c1" to evening + tomorrow + after)
            world.catalog.setFavorite(testKey(1), true)
            val viewModel = guide()
            val state = { viewModel.state.value }
            assertEquals(listOf(0, 1, 2), state().days.map { it.offset })
            assertEquals(listOf(now, now + day * halfHour, now + 2 * day * halfHour), state().days.map { it.atMillis })
            assertEquals(0, state().day)

            viewModel.showDay(1)
            runCurrent()
            assertEquals(1, state().day)
            assertEquals("Tomorrow's news", state().selected?.title)
            assertEquals((40 + day) * halfHour, state().cursor.windowStartMillis)
            viewModel.right()
            runCurrent()
            assertEquals("Tomorrow's film", state().selected?.title)

            viewModel.showDay(2)
            runCurrent()
            assertEquals("Sunday film" to 2, state().selected?.title to state().day)

            viewModel.showDay(0)
            runCurrent()
            assertEquals("News" to 0, state().selected?.title to state().day)
            assertEquals(40 * halfHour, state().cursor.windowStartMillis)
        }

    @Test
    fun aLaterProgrammeCanBeRemindedOfButNotOneOnNow() =
        test {
            world.guide.programmes.value = mapOf("c1" to evening)
            world.catalog.setFavorite(testKey(1), true)
            val viewModel = guide()
            assertEquals(
                "News",
                viewModel.state.value.selected
                    ?.title,
            )
            assertEquals(false, viewModel.state.value.selectedIsLater)
            viewModel.toggleReminder()
            runCurrent()
            assertEquals(emptyList(), world.reminders.all.value)
            viewModel.right()
            runCurrent()
            assertEquals(
                "Film",
                viewModel.state.value.selected
                    ?.title,
            )
            viewModel.toggleReminder()
            runCurrent()
            val reminder =
                world.reminders.all.value
                    .single()
            assertEquals("Film" to "Channel 1", reminder.title to reminder.channelName)
            assertEquals(41 * halfHour, reminder.startMillis)
            assertEquals(true, viewModel.state.value.selectedReminded)
            viewModel.toggleReminder()
            runCurrent()
            assertEquals(emptyList(), world.reminders.all.value)
            assertEquals(false, viewModel.state.value.selectedReminded)
        }

    @Test
    fun overlappingProgrammesAreCutByTheNext() {
        val tidy =
            Schedule.tidy(
                listOf(
                    programme("B", 2, 2),
                    programme("A", 0, 10),
                    programme("B again", 2, 1),
                    programme("C", 6, 1),
                ),
            )
        assertEquals(listOf("A" to 2L, "B" to 4L, "C" to 7L), tidy.map { it.title to it.endMillis / halfHour })
    }

    @Test
    fun theCursorKeepsItsMomentAndStaysInTheWindow() {
        val start = GuideCursor().notBefore(now)
        assertEquals(40 * halfHour, start.windowStartMillis)
        assertNull(start.up())
        assertNull(start.left(evening, now))
        val film = start.right(evening)
        assertEquals(41 * halfHour, film.timeMillis)
        assertEquals(40 * halfHour, film.windowStartMillis)
        val late = film.right(evening)
        assertEquals(46 * halfHour to 45 * halfHour, late.timeMillis to late.windowStartMillis)
        assertEquals(late, late.right(evening))
        assertEquals(film.timeMillis, late.left(evening, now)?.timeMillis)
        assertEquals(now, film.left(evening, now)?.timeMillis)
        assertEquals(film.timeMillis, film.down(3).timeMillis)
        assertEquals(
            2,
            film
                .down(3)
                .down(3)
                .down(3)
                .row,
        )
        // Without a guide there's nowhere to go, but the way back still works.
        assertEquals(film, film.right(emptyList()))
        assertEquals(now, film.left(emptyList(), now)?.timeMillis)
    }

    @Test
    fun theWindowFollowsTimeButNeverGoesBackPastNow() {
        val later = GuideCursor().notBefore(now).notBefore(now + 2 * halfHour)
        assertEquals(now + 2 * halfHour to 42 * halfHour, later.timeMillis to later.windowStartMillis)
    }

    @Test
    fun opensOnFavoritesWithAGuideThenCountries() =
        test {
            world.guide.programmes.value = mapOf("c1" to evening, "c2" to evening)
            listOf(2L, 3L).forEach { world.catalog.setFavorite(testKey(it), true) }
            val viewModel = guide()
            assertEquals(listOf(GuideTab(), GuideTab("US")), viewModel.state.value.tabs)
            assertEquals(GuideTab(), viewModel.state.value.tab)
            assertEquals(
                listOf("Channel 2"),
                viewModel.state.value.rows
                    .map { it.station.name },
            )
            assertEquals(
                "News",
                viewModel.state.value.selected
                    ?.title,
            )
            assertEquals(true, viewModel.right())
            runCurrent()
            assertEquals(
                "Film",
                viewModel.state.value.selected
                    ?.title,
            )
            assertEquals(false, viewModel.up())
            viewModel.open(GuideTab("US"))
            runCurrent()
            assertEquals(80, viewModel.state.value.rows.size)
            assertEquals(true, viewModel.state.value.query is ChannelQuery.WithGuide)
        }

    @Test
    fun withoutFavoritesItOpensOnTheFirstCountry() =
        test {
            world.guide.programmes.value = mapOf("c1" to evening)
            assertEquals(
                GuideTab("US"),
                guide().state.value.tab,
            )
        }

    @Test
    fun loadsOnlyRowsNearTheCursor() =
        test {
            world.guide.programmes.value = (1..80).associate { "c$it" to evening }
            val viewModel = guide()
            assertEquals(
                60,
                world.guide.requested
                    .last()
                    .size,
            )
            repeat(70) {
                viewModel.down()
                runCurrent()
            }
            assertEquals(70, viewModel.state.value.cursor.row)
            assertEquals(
                50,
                world.guide.requested
                    .last()
                    .size,
            )
            assertEquals(
                3,
                viewModel.state.value.row
                    ?.programmes
                    ?.size,
            )
        }

    @Test
    fun anEmptyGuideIsSaidToBeEmptyUntilOneArrives() =
        test {
            val viewModel = guide()
            assertEquals(true, viewModel.state.value.loaded)
            assertEquals(0, viewModel.state.value.rows.size)
            assertEquals(false, viewModel.left())
            world.guide.programmes.value = mapOf("c1" to evening)
            runCurrent()
            assertEquals(GuideTab("US"), viewModel.state.value.tab)
        }

    @Test
    fun listsShowWhatIsOnAndKeepUpWithTime() =
        test {
            world.guide.programmes.value = mapOf("c1" to evening)
            world.catalog.setFavorite(testKey(1), true)
            val viewModel =
                LibraryViewModel(
                    world.observeStations,
                    world.catalog,
                    FakeTitles(),
                    ToggleFavorite(world.catalog),
                    world.guideNow,
                )
            watch(viewModel.state)

            fun now(): String? =
                viewModel.state.value.stations
                    .single<StationItem>()
                    .now
                    ?.title
            assertEquals("News", now())
            world.now += 25 * minute
            advanceTimeBy(minute + 1)
            assertEquals("Film", now())
        }

    @Test
    fun aStationShowsWhatIsOnInWhicheverQualityHasAGuide() =
        test {
            world.guide.programmes.value = mapOf("c1" to evening)
            val variants = listOf(testChannel(9), testChannel(1).copy(guideId = "c1"))
            var found = NowNext()
            val station = Station("S", variants, variants.first())
            backgroundScope.launch { world.guideNow.of(station).collect { found = it } }
            runCurrent()
            assertEquals("News" to "Film", found.now?.title to found.next?.title)
        }

    @Test
    fun downloadsOnItsOwnOnlyWhenDueAndWanted() =
        test {
            world.vault.save(testSource, testAccount)
            val downloads = downloads()
            downloads.startIfDue(setOf(testSource))
            downloads.startIfDue(setOf(testSource))
            runCurrent()
            downloads.startIfDue(setOf(testSource))
            runCurrent()
            assertEquals(1, writer.finished)
            assertEquals(Operation.Done, downloads.operation.value)
            val settings = SettingsViewModel(world.settings)
            settings.nextGuideDownload()
            assertEquals(GuideDownload.WhenAsked, settings.playback.value.guideDownload)
            settings.nextWhileBrowsing()
            assertEquals(15, settings.playback.value.whileBrowsing.minutes)
            settings.chooseWhileBrowsing(WhileBrowsing.Off)
            assertEquals(WhileBrowsing.Off, settings.playback.value.whileBrowsing)
            settings.chooseLivePause(LivePause.Off)
            settings.nextLivePause()
            assertEquals(LivePause.Always, settings.playback.value.livePause)
            writer.loadedAt = 0
            downloads.startIfDue(setOf(testSource))
            runCurrent()
            assertEquals(1, writer.finished)
            downloads.start(setOf(testSource))
            runCurrent()
            assertEquals(2, writer.finished)
        }

    /** Another device can bring these at any time, also while something else is loading. */
    @Test
    fun whatAnotherDeviceBringsIsLoadedAsItComes() =
        test {
            world.provider.loading = 5.seconds
            val guides = RefreshGuide({ _, _ -> }, writer, world.vault, world.clock, world.guideAddresses, { _, _ -> })
            val channels = ChannelDownloads(world.refreshSources, backgroundScope)
            val arrivals =
                LoadArrivals(
                    world.refreshSources,
                    guides,
                    channels,
                    GuideDownloads(guides, world.settings, backgroundScope),
                )
            val wanted = setOf(SourceId(1), SourceId(2))
            val loading = backgroundScope.launch { arrivals(wanted) }

            suspend fun bring() = world.vault.save(world.sources.create("S"), testAccount)
            bring()
            runCurrent()
            assertEquals(Operation.Running, channels.operation.value)
            bring()
            advanceTimeBy(6.seconds)
            assertEquals(2, world.provider.loads, "the second, once the first is done")
            advanceTimeBy(20.seconds)
            assertEquals(Operation.Done, channels.operation.value)
            assertEquals(2, world.provider.loads)

            val before = writer.finished
            writer.loadedAt = 0
            writer.toLoad.value = setOf(SourceId(1))
            runCurrent()
            assertTrue(writer.finished > before, "a guide address")

            loading.cancel()
            bring()
            advanceTimeBy(20.seconds)
            assertEquals(2, world.provider.loads, "something plays")
        }

    @Test
    fun aSourceThatFailsDoesNotHoldBackTheOneThatCameMeanwhile() =
        test {
            world.provider.loading = 5.seconds
            val channels = ChannelDownloads(world.refreshSources, backgroundScope)
            val first = world.sources.create("Down for a moment")
            world.vault.save(first, testAccount)
            backgroundScope.launch {
                world.refreshSources.unloaded(setOf(first, SourceId(2))).collectLatest { channels.startWhenFree(it) }
            }
            runCurrent()
            world.provider.failure = ProviderException.Unreachable()
            world.vault.save(world.sources.create("S"), testAccount.copy(username = "other"))
            advanceTimeBy(6.seconds)
            world.provider.failure = null
            advanceTimeBy(20.seconds)
            assertEquals(
                0,
                world.sources.all.value
                    .count { it.refreshedAtEpochMillis == 0L },
            )
        }

    @Test
    fun largeWorkTakesTurns() =
        test {
            val work = LargeWork()
            val log = mutableListOf<String>()
            listOf("a", "b").forEach { name ->
                backgroundScope.launch {
                    work.run {
                        log += "$name starts"
                        delay(10.milliseconds)
                        log += "$name ends"
                    }
                }
            }
            advanceTimeBy(30)
            assertEquals(listOf("a starts", "a ends", "b starts", "b ends"), log)
        }
}
