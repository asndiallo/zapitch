package app.zapitch.presentation

import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.Station
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.usecase.ToggleFavorite
import app.zapitch.presentation.common.UiError
import app.zapitch.presentation.player.LastPlayed
import app.zapitch.presentation.player.PlayerViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

internal class PlayerViewModelTest : ViewModelTest() {
    private val world = FakeWorld((1L..3L).map(::testChannel))
    private val lastPlayed = LastPlayed()
    private var locateFailure: ProviderException? = null

    private suspend fun viewModel(
        firstId: Long,
        from: FakeWorld = world,
    ): PlayerViewModel {
        from.vault.save(testSource, testAccount)
        return PlayerViewModel(
            query = ChannelQuery.InCategory(testCategory),
            firstChannel = testKey(firstId),
            observeStations = from.observeStations,
            library = from.catalog,
            vault = from.vault,
            locator = { _, stream, _ ->
                locateFailure?.let { throw it }
                StreamLocation("s3cret/${stream.ref}")
            },
            settings = from.settings,
            lastPlayed = lastPlayed,
            clock = { 0 },
            toggleFavorite = ToggleFavorite(from.catalog),
            guide = from.guideNow,
        )
    }

    @Test
    fun startsOnTheChosenChannel() =
        test {
            val viewModel = viewModel(firstId = 2)
            advanceUntilIdle()
            assertEquals(
                2,
                viewModel.state.value.channel
                    ?.key
                    ?.id,
            )
            assertEquals(
                "s3cret/2",
                viewModel.state.value.stream
                    ?.location
                    ?.url,
            )
        }

    @Test
    fun zappingWrapsAroundAndRecordsHistory() =
        test {
            val viewModel = viewModel(firstId = 3)
            advanceUntilIdle()
            viewModel.next()
            viewModel.previous()
            viewModel.previous()
            advanceUntilIdle()
            assertEquals(listOf(3L, 1L, 3L, 2L), world.catalog.watched)
            assertEquals(2, lastPlayed.channel.value?.id)
        }

    @Test
    fun theStripHasTheFavoritesOrWhatWasWatchedLatelyWithoutThem() =
        test {
            world.catalog.markWatched(testKey(3), 1)
            val viewModel = viewModel(firstId = 2)
            advanceUntilIdle()
            val recent = viewModel.strip.first()
            assertEquals(false, recent.favorites)
            assertEquals(listOf(2L, 3L), recent.stations.map { it.station.preferred.key.id })
            world.catalog.setFavorite(testKey(3), true)
            world.catalog.setFavorite(testKey(1), true)
            advanceUntilIdle()
            val favorites = viewModel.strip.first()
            assertEquals(true, favorites.favorites)
            assertEquals(listOf(3L, 1L), favorites.stations.map { it.station.preferred.key.id })
            // Zapping goes on through what was picked from.
            val stations = favorites.stations.map { it.station }
            viewModel.choose(stations[0], stations)
            viewModel.next()
            assertEquals(1, viewModel.playing())
        }

    @Test
    fun aFavoritesNumberTunesToItAndZappingGoesOnThroughFavorites() =
        test {
            world.catalog.setFavorite(testKey(3), true)
            world.catalog.setFavorite(testKey(1), true)
            val viewModel = viewModel(firstId = 2)
            advanceUntilIdle()
            assertNull(viewModel.state.value.number)
            assertEquals(2, viewModel.state.value.favoriteCount)
            assertEquals(false, viewModel.tune(3))
            assertEquals(2, viewModel.playing())
            assertEquals(true, viewModel.tune(2))
            assertEquals(1, viewModel.playing())
            assertEquals(2, viewModel.state.value.number)
            viewModel.next()
            assertEquals(3, viewModel.playing())
            assertEquals(1, viewModel.state.value.number)
            // The channel before is one press away, as after any zap.
            viewModel.backToLast()
            assertEquals(1, viewModel.playing())
        }

    @Test
    fun aChannelFoundBySearchPlaysAndZappingGoesOnThroughWhatWasFound() =
        test {
            val viewModel = viewModel(firstId = 1)
            advanceUntilIdle()
            val found = listOf(8L, 9L).map(::testChannel).map { Station(it.name, listOf(it), it) }
            viewModel.choose(found[1], found)
            assertEquals(9, viewModel.playing())
            viewModel.next()
            assertEquals(8, viewModel.playing())
            viewModel.backToLast()
            assertEquals(9, viewModel.playing())
        }

    private fun PlayerViewModel.playing() =
        state.value.channel
            ?.key
            ?.id

    @Test
    fun goesBackToTheChannelBeforeAndForthAgain() =
        test {
            val viewModel = viewModel(firstId = 1)
            advanceUntilIdle()
            assertNull(viewModel.state.value.last)
            viewModel.backToLast()
            assertEquals(1, viewModel.playing())
            viewModel.next()
            assertEquals(
                "Channel 1",
                viewModel.state.value.last
                    ?.name,
            )
            viewModel.backToLast()
            assertEquals(1, viewModel.playing())
            viewModel.backToLast()
            assertEquals(2, viewModel.playing())
        }

    @Test
    fun startsFromTheNewestOtherRecentChannelAndZapsOnInItsList() =
        test {
            world.catalog.markWatched(testKey(3), 1)
            world.catalog.markWatched(testKey(1), 2)
            world.catalog.markWatched(testKey(2), 3)
            val viewModel = viewModel(firstId = 1)
            advanceUntilIdle()
            assertEquals(
                "Channel 2",
                viewModel.state.value.last
                    ?.name,
            )
            viewModel.backToLast()
            assertEquals(2, viewModel.playing())
            // Recent was 2, 1, 3 when the player opened; in the category, 1 is before 2.
            viewModel.previous()
            assertEquals(3, viewModel.playing())
            viewModel.backToLast()
            assertEquals(2, viewModel.playing())
        }

    @Test
    fun theChannelListIsTheListBeingZappedWithStarsAndWhatsOn() =
        test {
            val guided = FakeWorld((1L..3L).map { testChannel(it).copy(guideId = "c$it") })
            guided.guide.programmes.value =
                mapOf("c2" to listOf(Programme("News", null, guided.now - 1, guided.now + 60_000)))
            guided.catalog.setFavorite(testKey(3), true)
            val viewModel = viewModel(firstId = 1, from = guided)
            runCurrent()
            val items = viewModel.channels.first { list -> list.any { it.now != null } }
            assertEquals(listOf("Channel 1", "Channel 2", "Channel 3"), items.map { it.station.name })
            assertEquals(listOf(null, "News", null), items.map { it.now?.title })
            assertEquals(listOf(false, false, true), items.map { it.favorite })
            // Its guide checks what's on every minute for as long as it lives, so the test would never end.
            viewModel.viewModelScope.cancel()
        }

    @Test
    fun aChannelChosenFromTheListPlaysAndTheOneBeforeIsTheLast() =
        test {
            val viewModel = viewModel(firstId = 1)
            advanceUntilIdle()
            val third = viewModel.channels.first { it.isNotEmpty() }[2].station
            viewModel.choose(third)
            assertEquals(3, viewModel.playing())
            assertEquals(
                "Channel 1",
                viewModel.state.value.last
                    ?.name,
            )
            // The one already playing isn't restarted.
            viewModel.choose(third)
            advanceUntilIdle()
            assertEquals(listOf(1L, 3L), world.catalog.watched)
            viewModel.next()
            assertEquals(1, viewModel.playing())
        }

    @Test
    fun anyChannelInTheListCanBeStarred() =
        test {
            val viewModel = viewModel(firstId = 1)
            advanceUntilIdle()
            viewModel.toggleFavorite(viewModel.channels.first { it.isNotEmpty() }[1].station)
            advanceUntilIdle()
            assertEquals(listOf(false, true, false), viewModel.channels.first().map { it.favorite })
            assertEquals(false, viewModel.state.value.favorite)
        }

    @Test
    fun zappingASingleChannelDoesNotReopenIt() =
        test {
            val single = FakeWorld(listOf(testChannel(1)))
            val viewModel = viewModel(firstId = 1, from = single)
            advanceUntilIdle()
            viewModel.next()
            advanceUntilIdle()
            assertEquals(listOf(1L), single.catalog.watched)
        }

    @Test
    fun zappingDropsTheOldStreamBeforeFindingTheNext() =
        test {
            val viewModel = viewModel(firstId = 1)
            advanceUntilIdle()
            viewModel.next()
            assertNull(viewModel.state.value.stream)
        }

    @Test
    fun reloadingIsANewRequestEvenForTheSameUrl() =
        test {
            val viewModel = viewModel(firstId = 1)
            advanceUntilIdle()
            val first = viewModel.state.value.stream
            viewModel.reload()
            advanceUntilIdle()
            assertEquals(
                first?.location?.url,
                viewModel.state.value.stream
                    ?.location
                    ?.url,
            )
            assertNotEquals(first, viewModel.state.value.stream)
        }

    @Test
    fun reportsWhenAStreamCannotBeFoundAndRecovers() =
        test {
            locateFailure = ProviderException.Unreachable()
            val viewModel = viewModel(firstId = 1)
            advanceUntilIdle()
            assertEquals(UiError.Unreachable, viewModel.state.value.error)
            locateFailure = null
            viewModel.reload()
            advanceUntilIdle()
            assertNull(viewModel.state.value.error)
        }

    @Test
    fun stateNeverPrintsTheLogin() =
        test {
            val viewModel = viewModel(firstId = 1)
            advanceUntilIdle()
            assertFalse("s3cret" in viewModel.state.value.toString())
        }

    @Test
    fun aMissingLoginIsExplained() =
        test {
            val viewModel = viewModel(firstId = 1)
            world.vault.remove(testSource)
            advanceUntilIdle()
            assertEquals(UiError.InvalidLogin, viewModel.state.value.error)
        }

    private val grouped = FakeWorld(testStation("TF1", 1, 2, 3) + testChannel(9))

    @Test
    fun zapMovesBetweenStationsNotQualities() =
        test {
            val viewModel = viewModel(firstId = 1, from = grouped)
            advanceUntilIdle()
            viewModel.next()
            advanceUntilIdle()
            assertEquals(listOf(1L, 9L), grouped.catalog.watched)
        }

    @Test
    fun changingQualityIsRememberedAcrossZaps() =
        test {
            val viewModel = viewModel(firstId = 1, from = grouped)
            advanceUntilIdle()
            viewModel.chooseOtherQuality()
            viewModel.next()
            viewModel.previous()
            advanceUntilIdle()
            assertEquals(
                testKey(2),
                viewModel.state.value.channel
                    ?.key,
            )
            assertEquals(setOf(testKey(2)), grouped.catalog.chosen.value)
        }

    @Test
    fun failuresFallBackThroughEachQualityOnceWithoutBeingRemembered() =
        test {
            val viewModel = viewModel(firstId = 1, from = grouped)
            advanceUntilIdle()
            val played =
                List(4) {
                    viewModel.onFailed(PlaybackFailure.Interrupted)
                    advanceUntilIdle()
                    viewModel.state.value.channel
                        ?.key
                        ?.id
                }
            assertEquals(listOf<Long?>(2, 3, 3, 3), played)
            assertEquals(emptySet(), grouped.catalog.chosen.value)
        }

    @Test
    fun aQualityThisTvCantPlayMovesOnToAnother() =
        test {
            val viewModel = viewModel(firstId = 1, from = grouped)
            advanceUntilIdle()
            viewModel.onFailed(PlaybackFailure.Unplayable)
            advanceUntilIdle()
            assertEquals(
                testKey(2),
                viewModel.state.value.channel
                    ?.key,
            )
        }

    @Test
    fun aQualityThatSendsNoVideoMovesOnToAnother() =
        test {
            val viewModel = viewModel(firstId = 1, from = grouped)
            advanceUntilIdle()
            viewModel.onFailed(PlaybackFailure.NotVideo)
            advanceUntilIdle()
            assertEquals(
                testKey(2),
                viewModel.state.value.channel
                    ?.key,
            )
        }

    @Test
    fun aRefusalDoesNotTryOtherQualities() =
        test {
            val viewModel = viewModel(firstId = 1, from = grouped)
            advanceUntilIdle()
            viewModel.onFailed(PlaybackFailure.Refused)
            advanceUntilIdle()
            assertEquals(
                testKey(1),
                viewModel.state.value.channel
                    ?.key,
            )
        }

    @Test
    fun opensTheStationOfAnyQuality() =
        test {
            val viewModel = viewModel(firstId = 3, from = grouped)
            advanceUntilIdle()
            assertEquals(
                "TF1",
                viewModel.state.value.station
                    ?.name,
            )
            assertEquals(
                testKey(1),
                viewModel.state.value.channel
                    ?.key,
            )
        }

    @Test
    fun ungroupedQualitiesAreSeparateStations() =
        test {
            grouped.settings.update(PlaybackSettings(groupQualities = false))
            val viewModel = viewModel(firstId = 2, from = grouped)
            advanceUntilIdle()
            assertEquals(
                "TF1 FHD",
                viewModel.state.value.station
                    ?.name,
            )
            viewModel.chooseOtherQuality()
            advanceUntilIdle()
            assertEquals(
                testKey(2),
                viewModel.state.value.channel
                    ?.key,
            )
        }

    @Test
    fun ungroupedQualitiesHaveIdsOfTheirOwn() =
        test {
            grouped.settings.update(PlaybackSettings(groupQualities = false))
            val stations = grouped.observeStations(ChannelQuery.Exactly((1L..3L).map(::testKey))).first()
            assertEquals(3, stations.map { it.id }.distinct().size)
        }

    @Test
    fun theStarFollowsTheStationAndCanBeToggled() =
        test {
            val viewModel = viewModel(firstId = 1)
            advanceUntilIdle()
            assertEquals(false, viewModel.state.value.favorite)
            viewModel.toggleFavorite()
            advanceUntilIdle()
            assertEquals(true, viewModel.state.value.favorite)
            viewModel.next()
            advanceUntilIdle()
            assertEquals(false, viewModel.state.value.favorite)
            viewModel.previous()
            advanceUntilIdle()
            assertEquals(true, viewModel.state.value.favorite)
            viewModel.toggleFavorite()
            advanceUntilIdle()
            assertEquals(false, viewModel.state.value.favorite)
        }

    private fun PlayerViewModel.chooseOtherQuality() {
        val playing = state.value.channel
        checkNotNull(state.value.station)
            .variants
            .firstOrNull { it != playing }
            ?.let(::chooseQuality)
    }
}
