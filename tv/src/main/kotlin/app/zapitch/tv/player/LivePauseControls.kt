package app.zapitch.tv.player

import app.zapitch.domain.playback.KeptLive
import app.zapitch.domain.playback.LivePauseState

/** What the live controls need to pause, go back in what's kept, and return to live. */
internal class LivePauseControls(
    val state: LivePauseState = LivePauseState(),
    /** Asked by what shows it, since it changes all the time and the rest of the screen doesn't. */
    val kept: () -> KeptLive? = { null },
    val onPlayPause: () -> Unit = {},
    val onSkip: (forward: Boolean, repeats: Int) -> Unit = { _, _ -> },
    val onLive: () -> Unit = {},
) {
    companion object {
        /**
         * Far enough behind to say so. Live itself plays two to four seconds late, so saying it any sooner would show
         * someone who never went back a button that comes and goes. One press of back is always enough.
         */
        const val BEHIND_MILLIS = 8_000L
    }
}
