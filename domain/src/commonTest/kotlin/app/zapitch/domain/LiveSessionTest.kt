package app.zapitch.domain

import app.zapitch.domain.model.LivePause
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.playback.LivePauseState
import app.zapitch.domain.playback.LiveSession
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.port.LiveEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LiveSessionTest {
    private val news = StreamLocation("http://example.invalid/news.ts")
    private val sport = StreamLocation("http://example.invalid/sport.ts")

    /** Writes down what it's asked, in the order asked. */
    private class Engine : LiveEngine {
        val calls = mutableListOf<String>()

        fun take(): List<String> = calls.toList().also { calls.clear() }

        override fun playDirectly(
            location: StreamLocation,
            asHls: Boolean,
        ) {
            calls += if (asHls) "play ${location.url.name()} as HLS" else "play ${location.url.name()}"
        }

        override fun record(
            location: StreamLocation,
            recording: Long,
        ) {
            calls += "record ${location.url.name()} as $recording"
        }

        override fun playKept(
            recording: Long,
            playWhenReady: Boolean,
        ) {
            calls += if (playWhenReady) "play kept $recording" else "load kept $recording paused"
        }

        override fun closeRecorder() {
            calls += "close recorder"
        }

        override fun play() {
            calls += "resume"
        }

        override fun pause() {
            calls += "pause"
        }

        override fun seekTo(positionMillis: Long) {
            calls += "seek to $positionMillis"
        }

        override fun seekToLive() {
            calls += "seek to live"
        }

        override fun stop() {
            calls += "stop"
        }

        override fun fail(failure: PlaybackFailure) {
            calls += "fail $failure"
        }

        private fun String.name() = substringAfterLast('/').substringBefore('.')
    }

    private val engine = Engine()

    private fun session(livePause: LivePause) = LiveSession(livePause, engine)

    @Test
    fun alwaysKeepsAChannelFromTheStartAndPlaysWhatsKept() {
        val live = session(LivePause.Always)
        live.open(news)
        assertEquals(listOf("record news as 1"), engine.take())
        assertFalse(live.pause.value.available, "nothing kept yet")
        live.keptReady(1)
        assertEquals(listOf("play kept 1"), engine.take())
        assertEquals(LivePauseState(available = true, rewindable = true), live.pause.value)
        assertTrue(live.keeping)
    }

    @Test
    fun alwaysPausesThePlayerAndGoesLiveWithinWhatsKept() {
        val live = session(LivePause.Always)
        live.open(news)
        live.keptReady(1)
        engine.take()
        live.togglePause()
        assertEquals(listOf("pause"), engine.take())
        assertTrue(live.pause.value.paused)
        live.goLive()
        assertEquals(listOf("seek to live", "resume"), engine.take())
        assertFalse(live.pause.value.paused)
    }

    @Test
    fun whenPausedPlaysDirectlyAndStartsKeepingOnTheFirstPause() {
        val live = session(LivePause.WhenPaused)
        live.open(news)
        assertEquals(listOf("play news"), engine.take())
        assertTrue(live.pause.value.available)
        live.pause()
        assertEquals(listOf("record news as 1"), engine.take())
        assertTrue(live.pause.value.paused)
        // It carries on from about where it was paused, so it waits.
        live.keptReady(1)
        assertEquals(listOf("load kept 1 paused"), engine.take())
        live.resume()
        assertEquals(listOf("resume"), engine.take())
    }

    @Test
    fun whenPausedGoingLivePlaysFromTheProviderAndKeepsNoMore() {
        val live = session(LivePause.WhenPaused)
        live.open(news)
        live.pause()
        live.keptReady(1)
        engine.take()
        live.goLive()
        assertEquals(listOf("close recorder", "play news"), engine.take())
        assertFalse(live.keeping)
        assertEquals(LivePauseState(available = true), live.pause.value)
    }

    @Test
    fun whatsKeptCanBeGoneBackInPlayingOrPaused() {
        val live = session(LivePause.Always)
        live.open(news)
        live.seekTo(5_000)
        assertEquals(listOf("record news as 1"), engine.take(), "nothing kept yet")
        live.keptReady(1)
        engine.take()
        live.seekTo(5_000)
        live.pause()
        live.seekTo(3_000)
        assertEquals(listOf("seek to 5000", "pause", "seek to 3000"), engine.take())
        assertTrue(live.pause.value.paused)
    }

    @Test
    fun whatIsntKeptCantBeGoneBackIn() {
        val live = session(LivePause.WhenPaused)
        live.open(news)
        live.seekTo(5_000)
        assertEquals(listOf("play news"), engine.take())
        live.pause()
        live.keptReady(1)
        assertTrue(live.pause.value.rewindable)
        live.goLive()
        engine.take()
        live.seekTo(5_000)
        assertEquals(emptyList(), engine.take())
        assertFalse(live.pause.value.rewindable)
    }

    @Test
    fun offNeverPausesLiveTv() {
        val live = session(LivePause.Off)
        live.open(news)
        live.togglePause()
        assertEquals(listOf("play news"), engine.take())
        assertFalse(live.pause.value.paused)
    }

    @Test
    fun aStreamThatCantBeKeptIsPlayedDirectlyAndCantBePaused() {
        val live = session(LivePause.Always)
        live.open(news)
        live.notRecordable(1)
        assertEquals(listOf("record news as 1", "close recorder", "play news"), engine.take())
        assertEquals(LivePauseState(), live.pause.value)
        live.pause()
        assertEquals(emptyList(), engine.take())
    }

    @Test
    fun newsOfARecorderSinceReplacedIsIgnored() {
        val live = session(LivePause.Always)
        live.open(news)
        live.open(sport)
        engine.take()
        live.keptReady(1)
        live.notRecordable(1)
        live.recordingFailed(1, PlaybackFailure.Refused)
        assertEquals(emptyList(), engine.take())
        live.keptReady(2)
        assertEquals(listOf("play kept 2"), engine.take())
    }

    @Test
    fun aNewChannelClosesTheLastOnesRecorder() {
        val live = session(LivePause.Always)
        live.open(news)
        live.open(sport)
        assertEquals(listOf("record news as 1", "close recorder", "record sport as 2"), engine.take())
    }

    @Test
    fun anUnknownFormatIsTriedOnceAsHls() {
        val live = session(LivePause.Off)
        live.open(news)
        live.failed(PlaybackFailure.NotVideo, unknownContainer = true)
        live.failed(PlaybackFailure.NotVideo, unknownContainer = true)
        assertEquals(listOf("play news", "play news as HLS", "fail NotVideo"), engine.take())
        // A new channel gets its own try.
        live.open(sport)
        live.failed(PlaybackFailure.NotVideo, unknownContainer = true)
        assertEquals(listOf("play sport", "play sport as HLS"), engine.take())
    }

    @Test
    fun whatsKeptIsNeverTriedAsHls() {
        val live = session(LivePause.Always)
        live.open(news)
        live.keptReady(1)
        engine.take()
        live.failed(PlaybackFailure.NotVideo, unknownContainer = true)
        assertEquals(listOf("close recorder", "fail NotVideo"), engine.take())
    }

    @Test
    fun aFailedRecordingIsRecoveredFromUnpaused() {
        val live = session(LivePause.WhenPaused)
        live.open(news)
        live.pause()
        engine.take()
        live.recordingFailed(1, PlaybackFailure.Refused)
        assertEquals(listOf("close recorder", "fail Refused"), engine.take())
        assertFalse(live.pause.value.rewindable)
        assertFalse(live.pause.value.paused)
        assertFalse(live.keeping)
    }

    @Test
    fun aLiveStreamThatEndsWasDropped() {
        val live = session(LivePause.Off)
        live.open(news)
        live.ended()
        assertEquals(listOf("play news", "fail ${PlaybackFailure.Interrupted}"), engine.take())
    }

    @Test
    fun soundTakenByAnotherAppPausesAsIfAsked() {
        val live = session(LivePause.Off)
        live.open(news)
        live.pausedFromOutside()
        assertTrue(live.pause.value.paused)
        live.togglePause()
        assertFalse(live.pause.value.paused)
        assertEquals(listOf("play news", "resume"), engine.take())
    }

    @Test
    fun stoppingLetsGoOfEverything() {
        val live = session(LivePause.Always)
        live.open(news)
        live.keptReady(1)
        engine.take()
        live.stop()
        assertEquals(listOf("close recorder", "stop"), engine.take())
        assertEquals(LivePauseState(), live.pause.value)
        live.goLive()
        live.pause()
        assertEquals(emptyList(), engine.take(), "nothing to go back to")
    }
}
