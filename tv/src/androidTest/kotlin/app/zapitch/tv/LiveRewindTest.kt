package app.zapitch.tv

import app.zapitch.domain.playback.KeptLive
import app.zapitch.tv.player.LiveRewind
import org.junit.Assert.assertEquals
import org.junit.Test

class LiveRewindTest {
    private var playing = KeptLive(0, 60_000, 60_000)
    private val rewind = LiveRewind { playing }

    @Test
    fun aSkipAfterWatchingWithTheControlsHiddenStartsFromWherePlaybackIsNow() {
        rewind.update()
        // Ten minutes with nothing read.
        playing = KeptLive(0, 660_000, 660_000)
        rewind.skip(forward = false, repeats = 0)
        assertEquals(650_000L, rewind.target)
    }

    @Test
    fun severalPressesAddUpUntilTheJumpIsMade() {
        rewind.skip(forward = false, repeats = 0)
        playing = playing.copy(newestMillis = 60_400, positionMillis = 60_400)
        rewind.skip(forward = false, repeats = 0)
        assertEquals(40_000L, rewind.target)
        assertEquals(40_000L, rewind.kept?.positionMillis)
        rewind.forget()
        rewind.update()
        assertEquals(60_400L, rewind.kept?.positionMillis)
    }
}
