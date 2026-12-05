package app.zapitch.presentation

import app.zapitch.domain.model.StreamLocation
import app.zapitch.presentation.player.StreamRequest
import app.zapitch.presentation.player.StreamStep
import kotlin.test.Test
import kotlin.test.assertEquals

class StreamStepTest {
    private fun request(number: Int) = StreamRequest(number, StreamLocation("s3cret/$number"))

    @Test
    fun aNewRequestIsOpened() {
        assertEquals(StreamStep.Open, StreamStep.of(request(1), lastOpened = null))
        assertEquals(StreamStep.Open, StreamStep.of(request(2), lastOpened = 1))
    }

    @Test
    fun noRequestStopsThePlayer() {
        assertEquals(StreamStep.Stop, StreamStep.of(null, lastOpened = 1))
    }

    @Test
    fun aLinkAlreadyOpenedIsAskedForAgainRatherThanReopened() {
        // Coming back to the app: a new player, and the request the one before it opened.
        assertEquals(StreamStep.AskAgain, StreamStep.of(request(3), lastOpened = 3))
    }
}
