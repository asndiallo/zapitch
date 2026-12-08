package app.zapitch.tv.player

import app.zapitch.domain.playback.LivePauseState

/** What the live controls need to pause and go back to live. */
internal data class LivePauseControls(
    val state: LivePauseState = LivePauseState(),
    val behindMillis: Long = 0,
    val onPlayPause: () -> Unit = {},
    val onLive: () -> Unit = {},
) {
    /** Far enough behind to say so: a second or two is just the player's margin. */
    val behind: Boolean get() = behindMillis >= BEHIND_MILLIS

    private companion object {
        const val BEHIND_MILLIS = 3_000L
    }
}
