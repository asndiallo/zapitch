package app.zapitch.domain

import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.PlaybackRecovery
import app.zapitch.domain.playback.PlaybackStatus
import app.zapitch.domain.playback.ReconnectPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaybackRecoveryTest {
    private val recovery = PlaybackRecovery(ReconnectPolicy(listOf(1, 2)))

    private val status get() = recovery.status.value

    @Test
    fun aStreamLoadsThenPlays() {
        recovery.opening()
        assertEquals(PlaybackStatus.Loading, status)
        recovery.ready()
        assertEquals(PlaybackStatus.Playing, status)
        recovery.buffering()
        assertEquals(PlaybackStatus.Loading, status)
    }

    @Test
    fun aDroppedStreamIsAskedForAgainWithLongerWaitsThenFails() {
        recovery.opening()
        assertEquals(1L, recovery.failed(PlaybackFailure.Interrupted))
        assertEquals(PlaybackStatus.Reconnecting(1), status)
        // The new link answers the reconnect, so it doesn't start the attempts over.
        recovery.opening()
        recovery.buffering()
        assertEquals(PlaybackStatus.Reconnecting(1), status)
        assertEquals(2L, recovery.failed(PlaybackFailure.ServerError))
        recovery.opening()
        assertNull(recovery.failed(PlaybackFailure.Interrupted))
        assertEquals(PlaybackStatus.Failed(PlaybackFailure.Interrupted), status)
    }

    @Test
    fun playingAgainStartsTheAttemptsOver() {
        recovery.opening()
        recovery.failed(PlaybackFailure.Interrupted)
        recovery.opening()
        recovery.ready()
        assertEquals(1L, recovery.failed(PlaybackFailure.Interrupted))
    }

    @Test
    fun whatThisTvCantPlayIsNeverAskedForAgain() {
        // Asking again opens the provider connection for nothing: the next quality may play.
        recovery.opening()
        assertNull(recovery.failed(PlaybackFailure.Unplayable))
        assertEquals(PlaybackStatus.Failed(PlaybackFailure.Unplayable), status)
    }

    @Test
    fun anotherStreamStartsWithEveryAttempt() {
        recovery.opening()
        recovery.failed(PlaybackFailure.Interrupted)
        recovery.stopped()
        assertEquals(PlaybackStatus.Loading, status)
        recovery.opening()
        assertEquals(1L, recovery.failed(PlaybackFailure.Interrupted))
    }
}
