package app.zapitch.tv

import app.zapitch.tv.player.ondemand.WatchSeek
import org.junit.Assert.assertEquals
import org.junit.Test

class WatchSeekTest {
    private var playing = 60_000L
    private val seek = WatchSeek({ playing }, { 7_200_000 })

    @Test
    fun aSkipAfterWatchingWithTheControlsHiddenStartsFromWherePlaybackIsNow() {
        seek.skip(forward = false, repeats = 0)
        assertEquals(50_000L, seek.target)
        seek.forget()
        // An hour with nothing pressed.
        playing = 3_660_000
        seek.skip(forward = false, repeats = 0)
        assertEquals(3_650_000L, seek.target)
    }

    @Test
    fun severalPressesAddUpUntilTheJumpIsMade() {
        seek.skip(forward = false, repeats = 0)
        playing = 60_400
        seek.skip(forward = false, repeats = 0)
        assertEquals(40_000L, seek.target)
    }
}
