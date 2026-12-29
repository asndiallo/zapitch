package app.zapitch.tv.player.ondemand

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.zapitch.domain.playback.SeekSteps

/**
 * Where the presses of back and forward so far lead. The first counts from where playback is [now], as the screen's
 * own position isn't kept up to date while the controls are hidden.
 */
@Stable
internal class WatchSeek(
    private val now: () -> Long,
    private val durationMillis: () -> Long,
) {
    var target by mutableStateOf<Long?>(null)
        private set

    fun skip(
        forward: Boolean,
        repeats: Int,
    ) {
        target = SeekSteps.next(target ?: now(), repeats, forward, durationMillis())
    }

    fun forget() {
        target = null
    }
}
