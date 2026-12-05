package app.zapitch.domain

import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.ProviderLag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProviderLagTest {
    @Test
    fun aRefusalRightAfterTheLastStreamLetGoIsAskedAgain() {
        val waits = ProviderLag.waitsAfter(PlaybackFailure.Refused, sinceLetGoMillis = 20)
        assertTrue(waits.isNotEmpty())
        assertTrue(waits.sum() < 5_000, "a refusal from another device is still told within seconds")
    }

    @Test
    fun aRefusalLongAfterTheLastStreamIsFromSomeoneElse() {
        assertEquals(emptyList(), ProviderLag.waitsAfter(PlaybackFailure.Refused, sinceLetGoMillis = 60_000))
    }

    @Test
    fun aRefusalOfTheFirstStreamIsFromSomeoneElse() {
        assertEquals(emptyList(), ProviderLag.waitsAfter(PlaybackFailure.Refused, sinceLetGoMillis = null))
    }

    @Test
    fun onlyRefusalsAreAskedAgain() {
        PlaybackFailure.entries.filter { it != PlaybackFailure.Refused }.forEach {
            assertEquals(emptyList(), ProviderLag.waitsAfter(it, sinceLetGoMillis = 20), "$it")
        }
    }
}
