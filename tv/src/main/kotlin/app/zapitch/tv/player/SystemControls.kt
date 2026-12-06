package app.zapitch.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * What the TV's own controls, the assistant and media keys the player screens leave can do to [player]: play and pause
 * through [onPlay] and [onPause], and seek only when [seekable]. What to play stays the app's to choose.
 */
@OptIn(UnstableApi::class)
internal class SystemControls(
    player: Player,
    private val seekable: Boolean,
    private val onPlay: () -> Unit = player::play,
    private val onPause: () -> Unit = player::pause,
) : ForwardingSimpleBasePlayer(player) {
    override fun getState(): State {
        val state = super.getState()
        val allowed =
            state.availableCommands
                .buildUpon()
                .removeAll(*NEVER)
                .apply { if (!seekable) removeAll(*SEEKING) }
                .build()
        return state.buildUpon().setAvailableCommands(allowed).build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        if (playWhenReady) onPlay() else onPause()
        return Futures.immediateVoidFuture()
    }

    private companion object {
        val NEVER =
            intArrayOf(
                Player.COMMAND_STOP,
                Player.COMMAND_PREPARE,
                Player.COMMAND_SET_MEDIA_ITEM,
                Player.COMMAND_CHANGE_MEDIA_ITEMS,
                Player.COMMAND_SEEK_TO_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_SET_REPEAT_MODE,
                Player.COMMAND_SET_SHUFFLE_MODE,
                Player.COMMAND_SET_SPEED_AND_PITCH,
                Player.COMMAND_SET_PLAYLIST_METADATA,
                Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS,
            )
        val SEEKING =
            intArrayOf(
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
                Player.COMMAND_SEEK_BACK,
                Player.COMMAND_SEEK_FORWARD,
            )
    }
}
