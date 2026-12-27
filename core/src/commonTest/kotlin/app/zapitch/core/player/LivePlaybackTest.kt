package app.zapitch.core.player

import app.zapitch.domain.model.LivePause
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.playback.KeptLive
import app.zapitch.domain.playback.LivePauseState
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.PlaybackStatus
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

@OptIn(ExperimentalCoroutinesApi::class)
class LivePlaybackTest {
    private val player = FakePlayer()
    private val streams = MutableStateFlow<StreamRequest?>(null)
    private var requests = 0
    private val failures = mutableListOf<PlaybackFailure>()

    private val livePause = MutableStateFlow(LivePause.Off)

    private fun TestScope.playback(): LivePlayback =
        LivePlayback(
            player,
            streams,
            livePause,
            { requests++ },
            { failures += it },
            backgroundScope,
            testTimeSource,
        ).also {
            player.playback = it
            runCurrent()
            player.calls.clear()
        }

    @Test
    fun opensEachStreamAsked() =
        runTest {
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            playback.ready()
            assertEquals(listOf("open a"), player.calls)
            assertEquals(PlaybackStatus.Playing, playback.status.value)
        }

    @Test
    fun noStreamFreesTheConnection() =
        runTest {
            playback()
            streams.value = request(1, "a")
            runCurrent()
            streams.value = null
            runCurrent()
            assertEquals(listOf("open a", "stop"), player.calls)
        }

    @Test
    fun aDroppedStreamIsAskedForAgainAfterAWhile() =
        runTest {
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            playback.ended()
            assertEquals(PlaybackStatus.Reconnecting(1), playback.status.value)
            assertEquals(0, requests)
            advanceTimeBy(1_001)
            assertEquals(1, requests)
            assertEquals(listOf("open a", "stop"), player.calls)
        }

    @Test
    fun theNewLinkOfAReconnectKeepsCounting() =
        runTest {
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            playback.failed(httpStatus = 503, notVideo = false)
            advanceTimeBy(1_001)
            streams.value = request(2, "a")
            runCurrent()
            playback.failed(httpStatus = 503, notVideo = false)
            assertEquals(PlaybackStatus.Reconnecting(2), playback.status.value)
        }

    @Test
    fun aRefusalIsFinalAndTold() =
        runTest {
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            playback.failed(httpStatus = 403, notVideo = false)
            advanceTimeBy(60_000)
            assertEquals(PlaybackStatus.Failed(PlaybackFailure.Refused), playback.status.value)
            assertEquals(listOf(PlaybackFailure.Refused), failures)
            assertEquals(0, requests)
        }

    @Test
    fun whatIsNotVideoIsFinal() =
        runTest {
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            playback.failed(httpStatus = null, notVideo = true)
            assertEquals(listOf(PlaybackFailure.NotVideo), failures)
        }

    @Test
    fun anotherChannelCancelsAReconnect() =
        runTest {
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            playback.ended()
            // As the player's view model does: the old stream goes before the next one's link is found.
            streams.value = null
            runCurrent()
            streams.value = request(2, "b")
            runCurrent()
            advanceTimeBy(10_000)
            assertEquals(0, requests)
            assertEquals(PlaybackStatus.Loading, playback.status.value)
        }

    @Test
    fun closingFreesTheConnectionAndStopsFollowing() =
        runTest {
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            playback.close()
            streams.value = request(2, "b")
            runCurrent()
            assertEquals(listOf("open a", "stop"), player.calls)
        }

    @Test
    fun aRefusalJustAfterOurLastStreamClosedIsAskedAgain() =
        runTest {
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            playback.ready()
            // As on a change of channel: the provider may still count the stream that just closed.
            playback.letGo()
            streams.value = null
            runCurrent()
            streams.value = request(2, "b")
            runCurrent()
            advanceTimeBy(100)
            playback.failed(httpStatus = 458, notVideo = false)
            advanceTimeBy(301)
            playback.failed(httpStatus = 458, notVideo = false)
            advanceTimeBy(701)
            playback.ready()
            assertEquals(listOf("open a", "stop", "open b", "open b", "open b"), player.calls)
            assertEquals(emptyList(), failures)
            assertEquals(PlaybackStatus.Playing, playback.status.value)
        }

    @Test
    fun aRefusalLongAfterIsBelieved() =
        runTest {
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            playback.letGo()
            streams.value = null
            runCurrent()
            advanceTimeBy(5_000)
            streams.value = request(2, "b")
            runCurrent()
            playback.failed(httpStatus = 403, notVideo = false)
            advanceTimeBy(10_000)
            assertEquals(listOf(PlaybackFailure.Refused), failures)
            assertEquals(listOf("open a", "stop", "open b", "stop"), player.calls)
        }

    @Test
    fun liveTvIsNotPausedWhenNothingIsKept() =
        runTest {
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            playback.pause()
            assertEquals(LivePauseState(available = false, paused = false), playback.pauseState.value)
            assertEquals(listOf("open a"), player.calls)
        }

    @Test
    fun playingAgainResumesThePlayer() =
        runTest {
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            playback.resume()
            assertEquals(listOf("open a", "resume"), player.calls)
        }

    @Test
    fun aStreamThatFailsLettingGoDoesNotMakeItsOwnRefusalLag() =
        runTest {
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            // The player says a failed stream has let go just before it says it failed.
            playback.letGo()
            playback.failed(httpStatus = 403, notVideo = false)
            advanceTimeBy(10_000)
            assertEquals(listOf(PlaybackFailure.Refused), failures)
            assertEquals(listOf("open a", "stop"), player.calls)
        }

    @Test
    fun aRefusalStillThereAfterTheWaitsIsBelieved() =
        runTest {
            val playback = playback()
            playback.letGo()
            streams.value = request(1, "a")
            runCurrent()
            repeat(4) {
                playback.failed(httpStatus = 403, notVideo = false)
                advanceTimeBy(1_501)
            }
            assertEquals(listOf(PlaybackFailure.Refused), failures)
            assertEquals(listOf("open a", "open a", "open a", "open a", "stop"), player.calls)
        }

    @Test
    fun aRefusalIsMeasuredFromWhenThePlayerOpensTheStream() =
        runTest {
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            playback.ready()
            // A change of channel as libmpv makes it: asked for b, it lets go of a, and only then opens b.
            player.opensAtOnce = false
            streams.value = request(2, "b")
            runCurrent()
            advanceTimeBy(200)
            playback.letGo()
            playback.opening()
            advanceTimeBy(100)
            playback.failed(httpStatus = 458, notVideo = false)
            advanceTimeBy(301)
            playback.ready()
            assertEquals(emptyList(), failures)
            assertEquals(listOf("open a", "open b", "open b"), player.calls)
            assertEquals(PlaybackStatus.Playing, playback.status.value)
        }

    @Test
    fun aSecondFailureWhileReconnectingAsksOnce() =
        runTest {
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            playback.failed(httpStatus = 503, notVideo = false)
            playback.ended()
            assertEquals(PlaybackStatus.Reconnecting(1), playback.status.value, "counted once")
            advanceTimeBy(5_000)
            assertEquals(1, requests)
        }

    /** A channel that's kept from the start, and plays. */
    private fun TestScope.kept(): LivePlayback {
        livePause.value = LivePause.Always
        val playback = playback()
        streams.value = request(1, "a")
        runCurrent()
        playback.keptReady(1)
        player.kept = KeptLive(oldestMillis = 0, positionMillis = 57_000, newestMillis = 60_000)
        advanceTimeBy(501)
        return playback
    }

    @Test
    fun aKeptChannelPlaysFromWhatTheRecorderKeeps() =
        runTest {
            val playback = kept()
            assertEquals(listOf("record a", "resume", "kept from live"), player.calls)
            assertEquals(LivePauseState(available = true, rewindable = true), playback.pauseState.value)
            assertEquals(57_000, playback.kept.value?.positionMillis)
        }

    @Test
    fun severalPressesBackAreOneJump() =
        runTest {
            val playback = kept()
            player.calls.clear()
            repeat(3) { playback.skip(forward = false) }
            assertEquals(27_000, playback.kept.value?.positionMillis, "shown at once")
            assertEquals(emptyList(), player.calls)
            advanceTimeBy(401)
            assertEquals(listOf("kept from 27000"), player.calls)
            repeat(9) { playback.skip(forward = false) }
            assertEquals(0, playback.kept.value?.positionMillis, "never before what's kept")
        }

    @Test
    fun liveTakesBackAJumpThatHasNotStarted() =
        runTest {
            val playback = kept()
            player.calls.clear()
            playback.skip(forward = false)
            playback.goLive()
            advanceTimeBy(1_000)
            assertEquals(listOf("kept from live", "resume"), player.calls)
        }

    @Test
    fun pausedForLongerThanIsKeptItCarriesOnFromTheOldest() =
        runTest {
            val playback = kept()
            playback.pause()
            player.kept = KeptLive(oldestMillis = 90_000, positionMillis = 57_000, newestMillis = 1_890_000)
            advanceTimeBy(501)
            assertEquals(90_000, playback.kept.value?.positionMillis)
            player.calls.clear()
            playback.resume()
            assertEquals(listOf("kept from 90000", "resume"), player.calls)
        }

    @Test
    fun whatCannotBeKeptIsPlayedDirectly() =
        runTest {
            livePause.value = LivePause.Always
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            playback.notRecordable(1)
            assertEquals(listOf("record a", "close recorder", "open a"), player.calls)
            assertEquals(LivePauseState(), playback.pauseState.value)
        }

    @Test
    fun aRecorderRefusedAsTheLastStreamLetGoAsksAgain() =
        runTest {
            livePause.value = LivePause.Always
            val playback = playback()
            playback.letGo()
            streams.value = request(1, "a")
            runCurrent()
            playback.recordingFailed(1, httpStatus = 458)
            advanceTimeBy(301)
            playback.keptReady(1)
            assertEquals(listOf("record a", "record a", "resume", "kept from live"), player.calls)
            assertEquals(emptyList(), failures)
        }

    @Test
    fun aDroppedRecordingIsAskedForAgain() =
        runTest {
            val playback = kept()
            playback.recordingFailed(1, httpStatus = null)
            assertEquals(PlaybackStatus.Reconnecting(1), playback.status.value)
            runCurrent()
            assertEquals(null, playback.kept.value)
            advanceTimeBy(1_001)
            assertEquals(1, requests)
        }

    @Test
    fun keptOnlyWhenPausedItRecordsFromThePauseToGoingLive() =
        runTest {
            livePause.value = LivePause.WhenPaused
            val playback = playback()
            streams.value = request(1, "a")
            runCurrent()
            playback.pause()
            playback.keptReady(1)
            playback.goLive()
            assertEquals(
                listOf("open a", "record a", "pause", "kept from live", "close recorder", "open a"),
                player.calls,
            )
        }

    @Test
    fun changingTheSettingAsksForTheStreamAgain() =
        runTest {
            kept()
            assertEquals(0, requests)
            livePause.value = LivePause.Off
            runCurrent()
            assertEquals(1, requests)
        }

    private fun request(
        number: Int,
        url: String,
    ) = StreamRequest(number, StreamLocation(url))

    /** Opens what it's asked at once, as when nothing plays, unless [opensAtOnce] is off. */
    private class FakePlayer : LiveStreamPlayer {
        override var kept: KeptLive? = null
        val calls = mutableListOf<String>()
        var playback: LivePlayback? = null
        var opensAtOnce = true

        override fun open(
            location: StreamLocation,
            startAtMillis: Long,
        ) {
            calls += "open ${location.url}"
            if (opensAtOnce) playback?.opening()
        }

        override fun record(
            location: StreamLocation,
            recording: Long,
        ) {
            calls += "record ${location.url}"
            if (opensAtOnce) playback?.opening()
        }

        override fun playKept(fromMillis: Long?) {
            calls += "kept from ${fromMillis ?: "live"}"
        }

        override fun closeRecorder() {
            calls += "close recorder"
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
}
