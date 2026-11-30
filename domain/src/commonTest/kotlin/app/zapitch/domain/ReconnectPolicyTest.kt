package app.zapitch.domain

import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.ReconnectPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReconnectPolicyTest {
    private val policy = ReconnectPolicy(listOf(1, 2))

    @Test
    fun backsOffThenGivesUp() {
        val delays = List(3) { policy.next(PlaybackFailure.Interrupted) }
        assertEquals(listOf(1L, 2L, null), delays)
    }

    @Test
    fun neverRetriesRefusedStreams() {
        assertNull(policy.next(PlaybackFailure.Refused))
        assertEquals(0, policy.attempt)
    }

    @Test
    fun resetStartsOver() {
        policy.next(PlaybackFailure.ServerError)
        policy.reset()
        assertEquals(1L, policy.next(PlaybackFailure.ServerError))
    }

    @Test
    fun classifiesHttpStatuses() {
        assertEquals(PlaybackFailure.Interrupted, PlaybackFailure.of(null))
        assertEquals(PlaybackFailure.Refused, PlaybackFailure.of(403))
        assertEquals(PlaybackFailure.Refused, PlaybackFailure.of(458))
        assertEquals(PlaybackFailure.NotFound, PlaybackFailure.of(404))
        assertEquals(PlaybackFailure.ServerError, PlaybackFailure.of(502))
    }
}
