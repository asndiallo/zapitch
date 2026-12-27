package app.zapitch.tv.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import app.zapitch.domain.playback.KeptLive
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/** How often where playback is gets read, which is what a clock showing seconds needs. */
private val TICK = 500.milliseconds

/** Several presses become one jump. */
private val SETTLE = 400.milliseconds

/** Where playback is in the live TV that's kept, and where the presses of back and forward so far lead. */
@Stable
internal class LiveRewind(
    private val now: () -> KeptLive?,
) {
    private var read by mutableStateOf<KeptLive?>(null)

    var target by mutableStateOf<Long?>(null)
        private set

    val kept: KeptLive? get() = target?.let { read?.copy(positionMillis = it) } ?: read

    fun skip(
        forward: Boolean,
        repeats: Int,
    ) {
        // Hidden, nothing was read for as long as someone just watched.
        if (target == null) update()
        val from = kept ?: return
        target = from.skip(from.positionMillis, repeats, forward)
    }

    fun update() {
        read = now()
    }

    fun forget() {
        target = null
    }
}

/** Only read while [shown], as only the controls show it. */
@Composable
internal fun rememberLiveRewind(
    player: LivePlayer?,
    channel: Any?,
    shown: Boolean,
): LiveRewind {
    val current by rememberUpdatedState(player)
    val rewind = remember { LiveRewind { current?.kept() } }
    LaunchedEffect(player, channel) { rewind.forget() }
    LaunchedEffect(player, channel, shown) {
        rewind.update()
        while (shown) {
            delay(TICK)
            rewind.update()
        }
    }
    LaunchedEffect(rewind.target) {
        val target = rewind.target ?: return@LaunchedEffect
        delay(SETTLE)
        player?.seekTo(target)
        rewind.update()
        rewind.forget()
    }
    return rewind
}
