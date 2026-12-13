package app.zapitch.core.player

import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.PlaybackStatus
import app.zapitch.presentation.ondemand.WatchUiState
import app.zapitch.presentation.player.StreamRequest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class TitlePlaybackTest {
    private val hour = 3_600_000L
    private val states = MutableStateFlow(WatchUiState())
    private val player = FakePlayer()
    private val watch = FakeWatch()

    private class FakePlayer : TitlePlayer {
        val calls = mutableListOf<String>()
        override var positionMillis = -1L
        override var durationMillis = 0L

        override fun open(
            location: StreamLocation,
            startAtMillis: Long,
        ) {
            calls += "open ${location.url} $startAtMillis"
        }

        override fun seekTo(positionMillis: Long) {
            calls += "seek $positionMillis"
            this.positionMillis = positionMillis
        }

        override fun resume() {
            calls += "resume"
        }

        override fun pause() {
            calls += "pause"
        }

        override fun stop() {
            calls += "stop"
        }
    }

    private class FakeWatch : TitleWatch {
        val calls = mutableListOf<String>()
        val kept = mutableListOf<Long>()

        override fun reload() {
            calls += "reload"
        }

        override fun onProgress(
            positionMillis: Long,
            durationMillis: Long,
        ) {
            kept += positionMillis
        }

        override fun onEnded() {
            calls += "ended"
        }

        override fun next() {
            calls += "next"
        }

        override fun play(episode: Episode) {
            calls += "play ${episode.id}"
        }
    }

    private fun episode(id: Long) = Episode(id, 1, id.toInt(), "Episode $id", "mkv")

    /** Plays from [startAt], an hour long, until it's at [position]. */
    private fun TestScope.playing(
        position: Long,
        startAt: Long = 0,
        state: WatchUiState = WatchUiState(),
    ): TitlePlayback {
        val playback = TitlePlayback(player, states, watch, backgroundScope, testTimeSource)
        runCurrent()
        player.calls.clear()
        states.value = state.copy(stream = StreamRequest(1, StreamLocation("a")), startAtMillis = startAt)
        runCurrent()
        playback.opening()
        playback.ready()
        at(position)
        return playback
    }

    private fun TestScope.at(position: Long) {
        player.positionMillis = position
        player.durationMillis = hour
        advanceTimeBy(501)
    }

    @Test
    fun startsWhereItWasLeftAndKeepsThePlace() =
        runTest {
            val playback = playing(position = 600_000, startAt = 600_000)
            assertEquals(listOf("open a 600000"), player.calls)
            assertEquals(Progress(600_000, hour), playback.progress.value)
            advanceTimeBy(10_000)
            assertEquals(listOf(600_000L), watch.kept)
            at(700_000)
            playback.close()
            assertEquals(700_000, watch.kept.last())
            assertEquals("stop", player.calls.last())
        }

    @Test
    fun keepingThePlaceDoesNotOpenTheStreamAgain() =
        runTest {
            playing(position = 600_000)
            states.value = states.value.copy(progress = mapOf(null to Progress(600_000, hour)))
            runCurrent()
            assertEquals(listOf("open a 0"), player.calls)
            assertEquals(emptyList(), watch.calls)
        }

    @Test
    fun leavingBeforeItPlaysDoesNotLoseThePlace() =
        runTest {
            val playback = TitlePlayback(player, states, watch, backgroundScope, testTimeSource)
            states.value = WatchUiState(stream = StreamRequest(1, StreamLocation("a")), startAtMillis = 600_000)
            runCurrent()
            player.positionMillis = 0
            advanceTimeBy(20_000)
            playback.close()
            assertEquals(emptyList(), watch.kept)
        }

    @Test
    fun severalPressesBecomeOneJump() =
        runTest {
            val playback = playing(position = 600_000)
            repeat(3) { playback.skip(forward = true) }
            playback.skip(forward = false)
            assertEquals(620_000, playback.progress.value.positionMillis)
            advanceTimeBy(1_000)
            assertEquals(listOf("open a 0", "seek 620000"), player.calls)
        }

    @Test
    fun seekingStaysInsideTheTitle() =
        runTest {
            val playback = playing(position = 5_000)
            playback.skip(forward = false)
            assertEquals(0, playback.progress.value.positionMillis)
            playback.seekTo(2 * hour)
            assertEquals(hour, playback.progress.value.positionMillis)
        }

    @Test
    fun aDropHalfwayGoesOnInsteadOfCountingAsWatched() =
        runTest {
            val playback = playing(position = 1_800_000)
            playback.ended()
            assertEquals(listOf(1_800_000L), watch.kept)
            assertEquals(PlaybackStatus.Reconnecting(1), playback.status.value)
            advanceTimeBy(1_001)
            assertEquals(listOf("reload"), watch.calls)
            states.value = states.value.copy(stream = StreamRequest(2, StreamLocation("b")), startAtMillis = 1_800_000)
            runCurrent()
            assertEquals("open b 1800000", player.calls.last())
        }

    @Test
    fun aFileShorterThanItSaysEndsTheSecondTime() =
        runTest {
            val playback = playing(position = 1_800_000)
            playback.ended()
            advanceTimeBy(1_001)
            states.value = states.value.copy(stream = StreamRequest(2, StreamLocation("b")), startAtMillis = 1_800_000)
            runCurrent()
            playback.ready()
            at(1_801_000)
            playback.ended()
            assertEquals(listOf("reload", "ended"), watch.calls)
        }

    /** Opens the stream again where it was, as [TitleWatch.reload] asks for. */
    private fun TestScope.reopened(
        playback: TitlePlayback,
        id: Int,
        startAt: Long,
    ) {
        states.value = states.value.copy(stream = StreamRequest(id, StreamLocation("$id")), startAtMillis = startAt)
        runCurrent()
        playback.ready()
    }

    @Test
    fun twoDropsCloseTogetherAreNotTheEnd() =
        runTest {
            val playback = playing(position = 1_800_000)
            playback.ended()
            advanceTimeBy(1_001)
            reopened(playback, id = 2, startAt = 1_800_000)
            at(1_808_000)
            playback.ended()
            assertEquals(listOf("reload"), watch.calls)
            assertIs<PlaybackStatus.Reconnecting>(playback.status.value)
            assertEquals(1_808_000, watch.kept.last())
        }

    @Test
    fun aDropWherePlaybackOnceWentPastIsNotTheEnd() =
        runTest {
            val playback = playing(position = 1_800_000)
            playback.ended()
            advanceTimeBy(1_001)
            reopened(playback, id = 2, startAt = 1_800_000)
            at(1_900_000)
            playback.seekTo(1_800_000)
            advanceTimeBy(1_000)
            playback.ended()
            assertEquals(listOf("reload"), watch.calls)
        }

    @Test
    fun aTitleOfUnknownLengthEndsOnlyTheSecondTime() =
        runTest {
            val playback = playing(position = 1_200_000)
            player.durationMillis = 0
            advanceTimeBy(501)
            playback.ended()
            assertEquals(emptyList(), watch.calls)
            assertIs<PlaybackStatus.Reconnecting>(playback.status.value)
            advanceTimeBy(1_001)
            reopened(playback, id = 2, startAt = 1_200_000)
            player.positionMillis = 1_200_500
            advanceTimeBy(501)
            playback.ended()
            assertEquals(listOf("reload", "ended"), watch.calls)
        }

    @Test
    fun nothingMoreWhereItStoppedIsTheEnd() =
        runTest {
            val playback = playing(position = 1_800_000)
            playback.ended()
            advanceTimeBy(1_001)
            reopened(playback, id = 2, startAt = 1_800_000)
            playback.ended()
            assertEquals(listOf("reload", "ended"), watch.calls)
        }

    @Test
    fun leavingRightAfterSeekingKeepsTheNewPlace() =
        runTest {
            val playback = playing(position = 10_000)
            playback.seekTo(3_500_000)
            playback.close()
            assertEquals(listOf(3_500_000L), watch.kept)
            assertEquals(listOf("open a 0", "stop"), player.calls)
        }

    @Test
    fun theEndIsTheEnd() =
        runTest {
            playing(position = hour - 400).ended()
            assertEquals(listOf("ended"), watch.calls)
        }

    @Test
    fun endingBeforeAnythingPlayedIsAFailure() =
        runTest {
            val playback = TitlePlayback(player, states, watch, backgroundScope, testTimeSource)
            states.value = WatchUiState(stream = StreamRequest(1, StreamLocation("a")))
            runCurrent()
            playback.ended()
            assertIs<PlaybackStatus.Reconnecting>(playback.status.value)
            assertEquals(emptyList(), watch.calls)
        }

    @Test
    fun aRefusalWhileTheLastStreamIsStillCountedIsTriedAgainAtTheSamePlace() =
        runTest {
            val playback = playing(position = 1_000)
            playback.letGo()
            states.value = states.value.copy(stream = StreamRequest(2, StreamLocation("b")), startAtMillis = 60_000)
            runCurrent()
            playback.opening()
            playback.failed(httpStatus = 403, notVideo = false)
            advanceTimeBy(2_000)
            assertEquals(listOf("open a 0", "open b 60000", "open b 60000"), player.calls)
        }

    @Test
    fun aRefusalOtherwiseIsFinal() =
        runTest {
            val playback = playing(position = 1_000)
            playback.failed(httpStatus = 403, notVideo = false)
            advanceTimeBy(60_000)
            assertEquals(PlaybackStatus.Failed(PlaybackFailure.Refused), playback.status.value)
            assertEquals(emptyList(), watch.calls)
        }

    @Test
    fun theNextEpisodeIsOfferedAndStartsOnceOnItsOwn() =
        runTest {
            val series = WatchUiState(episode = episode(1), next = episode(2))
            val playback = playing(position = hour - 60_000, state = series)
            assertNull(playback.upNext.value)
            at(hour - 44_000)
            assertEquals(UpNextOffer(episode(2), 10_000), playback.upNext.value)
            at(hour - 40_000)
            assertEquals(6_000, assertNotNull(playback.upNext.value).countdownMillis)
            at(hour - 34_000)
            at(hour - 33_000)
            assertEquals(listOf("next"), watch.calls)
            assertNull(playback.upNext.value)
        }

    @Test
    fun withoutAutoplayItOnlyOffersAndADismissedOfferStaysAway() =
        runTest {
            val series = WatchUiState(episode = episode(1), next = episode(2), autoplay = false)
            val playback = playing(position = hour - 40_000, state = series)
            assertNull(assertNotNull(playback.upNext.value).countdownMillis)
            at(hour - 20_000)
            playback.dismissUpNext()
            at(hour - 10_000)
            assertNull(playback.upNext.value)
            assertEquals(emptyList(), watch.calls)
        }

    @Test
    fun choosingAnotherEpisodeKeepsThePlaceInThisOne() =
        runTest {
            playing(position = 700_000).play(episode(3))
            assertEquals(listOf(700_000L), watch.kept)
            assertEquals(listOf("play 3"), watch.calls)
        }

    @Test
    fun pausingHoldsThePlayer() =
        runTest {
            val playback = playing(position = 1_000)
            playback.pause()
            assertEquals(true, playback.paused.value)
            playback.resume()
            assertEquals(listOf("open a 0", "pause", "resume"), player.calls)
            assertEquals(false, playback.paused.value)
        }

    @Test
    fun closingAfterTheEndKeepsNoOlderPlace() =
        runTest {
            val playback = playing(position = hour - 10_000)
            watch.kept.clear()
            playback.ended()
            playback.close()
            assertEquals(listOf("ended"), watch.calls)
            assertEquals(emptyList(), watch.kept)
        }

    @Test
    fun pausingHoldsWhileTheStreamIsOpenedAgain() =
        runTest {
            val playback = playing(position = 600_000)
            playback.ended()
            playback.pause()
            player.calls.clear()
            advanceTimeBy(2_000)
            states.value = states.value.copy(stream = StreamRequest(2, StreamLocation("b")), startAtMillis = 600_000)
            runCurrent()
            assertEquals(listOf("open b 600000", "pause"), player.calls)
            assertEquals(true, playback.paused.value)
        }

    @Test
    fun pausingHoldsWhenARefusedStreamIsTriedAgain() =
        runTest {
            val playback = playing(position = 1_000)
            playback.letGo()
            states.value = states.value.copy(stream = StreamRequest(2, StreamLocation("b")), startAtMillis = 60_000)
            runCurrent()
            playback.opening()
            playback.failed(httpStatus = 403, notVideo = false)
            playback.pause()
            player.calls.clear()
            advanceTimeBy(2_000)
            assertEquals(listOf("open b 60000", "pause"), player.calls)
            assertEquals(true, playback.paused.value)
        }

    @Test
    fun anotherEpisodeStartsPlayingAfterAPause() =
        runTest {
            val playback = playing(position = 600_000, state = WatchUiState(episode = episode(1)))
            playback.pause()
            states.value = WatchUiState(episode = episode(2))
            runCurrent()
            player.calls.clear()
            states.value = states.value.copy(stream = StreamRequest(2, StreamLocation("b")))
            runCurrent()
            assertEquals(listOf("open b 0"), player.calls)
            assertEquals(false, playback.paused.value)
        }

    @Test
    fun theSameEpisodeChosenAgainStartsPlayingAfterAPause() =
        runTest {
            val playback = playing(position = 600_000, state = WatchUiState(episode = episode(1)))
            playback.pause()
            playback.play(episode(1))
            states.value = WatchUiState(episode = episode(1))
            runCurrent()
            player.calls.clear()
            states.value = states.value.copy(stream = StreamRequest(2, StreamLocation("b")))
            runCurrent()
            assertEquals(listOf("open b 0"), player.calls)
            assertEquals(false, playback.paused.value)
        }

    @Test
    fun movingWhileItReconnectsGoesOnFromThere() =
        runTest {
            val playback = playing(position = 600_000)
            playback.ended()
            player.calls.clear()
            playback.seekTo(1_800_000)
            assertEquals(1_800_000, watch.kept.last())
            // Even when the new link was already being asked for.
            states.value = states.value.copy(stream = StreamRequest(2, StreamLocation("b")), startAtMillis = 600_000)
            runCurrent()
            advanceTimeBy(1_000)
            assertEquals(listOf("open b 1800000"), player.calls)
            assertEquals(1_800_000, playback.progress.value.positionMillis)
        }

    @Test
    fun aMoveMadeWhileReconnectingIsNotUsedTwice() =
        runTest {
            val playback = playing(position = 600_000)
            playback.ended()
            playback.seekTo(1_800_000)
            reopened(playback, id = 2, startAt = 1_800_000)
            playback.ended()
            player.calls.clear()
            states.value = states.value.copy(stream = StreamRequest(9, StreamLocation("c")), startAtMillis = 1_900_000)
            runCurrent()
            assertEquals(listOf("open c 1900000"), player.calls)
        }

    @Test
    fun aMoveStillSettlingAsItDropsIsKept() =
        runTest {
            val playback = playing(position = 600_000)
            playback.seekTo(1_800_000)
            playback.failed(httpStatus = 500, notVideo = false)
            playback.close()
            assertEquals(1_800_000, watch.kept.last())
        }
}
