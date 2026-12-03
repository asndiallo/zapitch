package app.zapitch.tv.player.ondemand

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.ReconnectPolicy
import app.zapitch.tv.player.PlaybackStatus
import app.zapitch.tv.player.StreamSources
import app.zapitch.tv.player.failure
import app.zapitch.tv.player.renderers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Plays files from start to end. Owns one ExoPlayer, so at most one provider connection is open at a time. */
@OptIn(UnstableApi::class)
class OnDemandPlayer(
    private val context: Context,
    private val requestStream: () -> Unit,
    private val onEnded: () -> Unit,
    private val reconnectPolicy: ReconnectPolicy = ReconnectPolicy(),
) : Player.Listener {
    private val handler = Handler(Looper.getMainLooper())
    private var reconnecting = false

    private val _status = MutableStateFlow<PlaybackStatus>(PlaybackStatus.Loading)
    val status: StateFlow<PlaybackStatus> = _status.asStateFlow()

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    private val _tracks = MutableStateFlow(PlayerTracks())
    val tracks: StateFlow<PlayerTracks> = _tracks.asStateFlow()

    val player: ExoPlayer =
        ExoPlayer
            .Builder(context, renderers(context))
            .setLoadControl(
                DefaultLoadControl
                    .Builder()
                    .setTargetBufferBytes(MAX_BUFFER_BYTES)
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .build(),
            ).build()
            .also {
                it.playWhenReady = true
                it.addListener(this)
            }

    val positionMillis: Long get() = player.currentPosition.coerceAtLeast(0)

    val durationMillis: Long get() = player.duration.takeIf { it != C.TIME_UNSET } ?: 0

    fun open(
        location: StreamLocation,
        startAtMillis: Long,
    ) {
        handler.removeCallbacksAndMessages(null)
        if (!reconnecting) {
            reconnectPolicy.reset()
            _status.value = PlaybackStatus.Loading
        }
        reconnecting = false
        player.stop()
        val source = StreamSources.factory(context, location.headers).createMediaSource(MediaItem.fromUri(location.url))
        player.setMediaSource(source, startAtMillis)
        player.playWhenReady = true
        player.prepare()
    }

    /** Frees the provider connection, for example while the next episode is being found. */
    fun stop() {
        handler.removeCallbacksAndMessages(null)
        reconnecting = false
        player.stop()
        player.clearMediaItems()
        _status.value = PlaybackStatus.Loading
    }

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

    fun select(track: PlayerTrack) {
        player.trackSelectionParameters =
            player.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(track.type, false)
                .setOverrideForType(TrackSelectionOverride(track.group, track.index))
                .build()
    }

    fun disableSubtitles() {
        player.trackSelectionParameters =
            player.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
    }

    fun release() {
        handler.removeCallbacksAndMessages(null)
        player.release()
    }

    override fun onPlayWhenReadyChanged(
        playWhenReady: Boolean,
        reason: Int,
    ) {
        _paused.value = !playWhenReady
    }

    override fun onTracksChanged(tracks: Tracks) {
        _tracks.value = PlayerTracks.of(tracks)
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        when (playbackState) {
            Player.STATE_READY -> {
                reconnectPolicy.reset()
                _status.value = PlaybackStatus.Playing
            }

            Player.STATE_BUFFERING -> {
                if (reconnectPolicy.attempt == 0) _status.value = PlaybackStatus.Loading
            }

            Player.STATE_ENDED -> {
                onEnded()
            }

            // Idle follows an error or a stop, which are handled where they happen.
            Player.STATE_IDLE -> {}
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        val failure: PlaybackFailure = error.failure()
        val delay = if (error.isUnplayableHere()) null else reconnectPolicy.next(failure)
        if (delay == null) {
            player.stop()
            _status.value = PlaybackStatus.Failed(failure)
        } else {
            _status.value = PlaybackStatus.Reconnecting(reconnectPolicy.attempt)
            reconnecting = true
            player.stop()
            handler.postDelayed(requestStream, delay)
        }
    }

    /** Asking again can't help when this device can't decode the file. */
    private fun PlaybackException.isUnplayableHere() =
        errorCode in PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED until DRM_ERRORS

    private companion object {
        /** TVs give an app little memory, and 4K files would otherwise fill it. */
        const val MAX_BUFFER_BYTES = 40 * 1024 * 1024

        /** Parsing and decoding errors come before these. */
        const val DRM_ERRORS = PlaybackException.ERROR_CODE_DRM_UNSPECIFIED
    }
}
