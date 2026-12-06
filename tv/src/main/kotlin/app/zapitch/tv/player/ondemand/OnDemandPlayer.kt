package app.zapitch.tv.player.ondemand

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.playback.BufferPlan
import app.zapitch.domain.playback.PlaybackStatus
import app.zapitch.tv.player.PlaybackSession
import app.zapitch.tv.player.StreamSources
import app.zapitch.tv.player.TrackChoice
import app.zapitch.tv.player.loadControl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Plays files from start to end. Owns one ExoPlayer, so at most one provider connection is open at a time. */
@OptIn(UnstableApi::class)
class OnDemandPlayer(
    private val context: Context,
    private val requestStream: () -> Unit,
    onEnded: () -> Unit,
) : Player.Listener {
    private val session = PlaybackSession(context, loadControl(BufferPlan.onDemand), requestStream, onEnded)

    val status: StateFlow<PlaybackStatus> = session.status

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    val player: ExoPlayer =
        session.player.also {
            it.playWhenReady = true
            it.addListener(this)
        }

    val tracks: TrackChoice = session.tracks

    val positionMillis: Long get() = player.currentPosition.coerceAtLeast(0)

    val durationMillis: Long get() = player.duration.takeIf { it != C.TIME_UNSET } ?: 0

    fun open(
        location: StreamLocation,
        startAtMillis: Long,
    ) {
        session.opening()
        player.stop()
        val source = StreamSources.factory(context, location.headers).createMediaSource(MediaItem.fromUri(location.url))
        player.setMediaSource(source, startAtMillis)
        player.playWhenReady = true
        player.prepare()
    }

    /** Frees the provider connection, for example while the next episode is being found. */
    fun stop() = session.stop()

    fun retry() {
        stop()
        requestStream()
    }

    fun togglePause() {
        player.playWhenReady = !player.playWhenReady
    }

    fun seekTo(positionMillis: Long) {
        val end = durationMillis
        player.seekTo(if (end > 0) positionMillis.coerceIn(0, end) else positionMillis.coerceAtLeast(0))
    }

    fun release() = session.release()

    override fun onPlayWhenReadyChanged(
        playWhenReady: Boolean,
        reason: Int,
    ) {
        _paused.value = !playWhenReady
    }
}
