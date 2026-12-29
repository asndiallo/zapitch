package app.zapitch.presentation

import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.HomeScreenEntry
import app.zapitch.domain.model.HomeScreenLink
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.HomeScreenRow
import app.zapitch.domain.usecase.UpdateHomeScreen
import app.zapitch.presentation.app.ActiveProfile
import app.zapitch.presentation.app.AppState
import app.zapitch.presentation.app.AppViewModel
import app.zapitch.presentation.app.AskedToWatch
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

internal class HomeScreenTest : ViewModelTest() {
    private class FakeRow : HomeScreenRow {
        var held = emptyList<HomeScreenEntry>()
        var writes = 0
        private var nextId = 1L

        override suspend fun entries() = held

        override suspend fun put(
            profile: ProfileId,
            item: ContinueItem,
            replacing: HomeScreenEntry?,
        ) {
            writes++
            val link = HomeScreenLink(profile, item.playable)
            held = held - setOfNotNull(replacing) + HomeScreenEntry(nextId++, link, item.watchedAtEpochMillis, false)
        }

        override suspend fun remove(entry: HomeScreenEntry) {
            held = held - entry
        }

        fun dismissAll() {
            held = held.map { it.copy(dismissed = true) }
        }
    }

    private val me = ProfileId(1)
    private val other = ProfileId(2)
    private val row = FakeRow()
    private val titles = FakeTitles()
    private val settings = FakeSettings()
    private val profiles =
        FakeProfiles().apply {
            all.value = listOf(me, other).map { Profile(it, "P${it.value}", ProfileColor.Lime, emptySet()) }
        }
    private val update = UpdateHomeScreen(row, profiles, settings) { titles }

    private fun item(
        id: Long,
        at: Long,
        minutes: Int = 10,
        episode: Long? = null,
    ) = ContinueItem(
        PlayableKey(testTitle(id, if (episode == null) TitleKind.Movie else TitleKind.Show).key, episode),
        "Title $id",
        null,
        progress = Progress(minutes * 60_000L, 6_000_000),
        watchedAtEpochMillis = at,
    )

    private fun lock(
        profile: ProfileId,
        kids: Boolean = false,
    ) {
        profiles.all.value =
            profiles.all.value.map { if (it.id == profile) it.copy(hasPin = true, kids = kids) else it }
    }

    private fun ids() =
        row.held.map {
            it.link
                ?.playable
                ?.title
                ?.id
        }

    @Test
    fun onlyWhatChangedIsWrittenAndWhatEndedGoes() =
        test {
            titles.watched.value = listOf(item(1, at = 5), item(2, at = 4), item(3, at = 3, minutes = 0))
            update(me)
            assertEquals(listOf<Long?>(1, 2), ids())
            update(me)
            assertEquals(2, row.writes)
            titles.watched.value = listOf(item(2, at = 9))
            update(me)
            assertEquals(3, row.writes)
            assertEquals(listOf<Long?>(2), ids())
        }

    @Test
    fun aShowsNextEpisodeTakesThePlaceOfTheLast() =
        test {
            titles.watched.value = listOf(item(1, at = 1, episode = 11))
            update(me)
            titles.watched.value = listOf(item(1, at = 2, episode = 12))
            update(me)
            assertEquals(
                listOf<Long?>(12),
                row.held.map { it.link?.playable?.episode },
            )
        }

    @Test
    fun whereThePlayerStoppedCanBeSavedAfterTheAppIsLeft() =
        test {
            titles.watched.value = listOf(item(1, at = 1))
            val job = launch { update(me) }
            runCurrent()
            titles.watched.value = listOf(item(1, at = 2, minutes = 20))
            advanceUntilIdle()
            assertEquals(listOf(2L), row.held.map { it.watchedAtEpochMillis })
            assertEquals(true, job.isCompleted)
        }

    @Test
    fun oneTakenOffReturnsOnlyOnceWatchedAgain() =
        test {
            titles.watched.value = listOf(item(1, at = 1))
            update(me)
            row.dismissAll()
            update(me)
            assertEquals(listOf(true), row.held.map { it.dismissed })
            titles.watched.value = listOf(item(1, at = 2))
            update(me)
            assertEquals(listOf(false), row.held.map { it.dismissed })
        }

    @Test
    fun aProfileWithAPinShowsNothingButAKidsOneDoes() =
        test {
            titles.watched.value = listOf(item(1, at = 1))
            update(me)
            lock(me)
            // Even before anyone is chosen again.
            update(null)
            assertEquals(emptyList(), row.held)
            update(me)
            assertEquals(emptyList(), row.held)
            lock(me, kids = true)
            update(me)
            assertEquals(1, row.held.size)
        }

    @Test
    fun theRowFollowsWhoIsWatchingAndTheSetting() =
        test {
            titles.watched.value = listOf(item(1, at = 1))
            update(me)
            update(null)
            assertEquals(listOf<ProfileId?>(me), row.held.map { it.link?.profile })
            update(other)
            assertEquals(listOf<ProfileId?>(other), row.held.map { it.link?.profile })
            settings.update(PlaybackSettings(homeScreenRow = false))
            update(other)
            assertEquals(emptyList(), row.held)
        }

    private val link = HomeScreenLink(me, PlayableKey(testTitle(1).key))

    @Test
    fun anEntryEntersItsProfileWhenNobodyIsWatching() =
        test {
            val asked = AskedToWatch().also { it.ask(link) }
            val app = AppViewModel(profiles, ActiveProfile(), asked)
            advanceUntilIdle()
            assertEquals(me, assertIs<AppState.Watching>(app.state.value).profile.id)
            // Left for the profile's screens to open.
            assertEquals(link, asked.link.value)
        }

    @Test
    fun anEntryNeverTakesOverFromAnotherProfile() =
        test {
            val asked = AskedToWatch()
            val app = AppViewModel(profiles, ActiveProfile().apply { select(other) }, asked)
            asked.ask(link)
            advanceUntilIdle()
            assertEquals(other, assertIs<AppState.Watching>(app.state.value).profile.id)
            assertNull(asked.link.value)
        }

    @Test
    fun anEntryOfAProfileThatNowHasAPinAsksForItOnce() =
        test {
            lock(me)
            val asked = AskedToWatch().also { it.ask(link) }
            val app = AppViewModel(profiles, ActiveProfile(), asked)
            advanceUntilIdle()
            assertIs<AppState.Unlock>(app.state.value)
            app.cancelUnlock()
            advanceUntilIdle()
            assertIs<AppState.PickProfile>(app.state.value)
            assertNull(asked.link.value)
        }
}
