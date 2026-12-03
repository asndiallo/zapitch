package app.zapitch.tv.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import app.zapitch.domain.model.Buffering
import app.zapitch.domain.model.StreamHeaders
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.ReconnectPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Owns one ExoPlayer, so at most one provider connection is open at a time. */
@OptIn(UnstableApi::class)
class LivePlayer(
    private val context: Context,
    buffering: Buffering,
    private val requestStream: () -> Unit,
    private val reconnectPolicy: ReconnectPolicy = ReconnectPolicy(),
) : Player.Listener {
    private val handler = Handler(Looper.getMainLooper())
    private var reconnecting = false
    private var current: StreamLocation? = null
    private var triedAsHls = false

    private val _status = MutableStateFlow<PlaybackStatus>(PlaybackStatus.Loading)
    val status: StateFlow<PlaybackStatus> = _status.asStateFlow()

    val player: ExoPlayer =
        ExoPlayer
            .Builder(context, renderers(context))
            .setLoadControl(loadControl(buffering))
            .build()
            .also { it.addListener(this) }

    val tracks = TrackChoice(player)

    /** Plays [location]. Unless it answers a reconnect, it starts with a full set of attempts. */
    fun open(location: StreamLocation) {
        cancelReconnect()
        if (!reconnecting) {
            reconnectPolicy.reset()
            _status.value = PlaybackStatus.Loading
        }
        reconnecting = false
        current = location
        triedAsHls = false
        start(MediaItem.fromUri(location.url), location.headers)
    }

    /** Frees the provider connection, for example while the next channel is being found. */
    fun stop() {
        cancelReconnect()
        reconnecting = false
        current = null
        player.stop()
        player.clearMediaItems()
        _status.value = PlaybackStatus.Loading
    }

    fun retry() {
        stop()
        requestStream()
    }

    fun release() {
        cancelReconnect()
        player.release()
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

            // A live stream that ends has been dropped by the server.
            Player.STATE_ENDED -> {
                recover(PlaybackFailure.Interrupted)
            }

            // Idle follows an error or a stop, which are handled where they happen.
            Player.STATE_IDLE -> {}
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        val location = current
        if (location != null && !triedAsHls && error.isUnknownContainer()) {
            // Many links hide that they're HLS playlists, so the address alone can't tell.
            triedAsHls = true
            val item =
                MediaItem
                    .Builder()
                    .setUri(location.url)
                    .setMimeType(MimeTypes.APPLICATION_M3U8)
                    .build()
            start(item, location.headers)
        } else {
            recover(error.failure())
        }
    }

    private fun start(
        item: MediaItem,
        headers: StreamHeaders,
    ) {
        player.stop()
        player.setMediaSource(StreamSources.factory(context, headers).createMediaSource(item))
        player.playWhenReady = true
        player.prepare()
    }

    private fun recover(failure: PlaybackFailure) {
        val delay = reconnectPolicy.next(failure)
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

    private fun cancelReconnect() = handler.removeCallbacksAndMessages(null)

    private fun PlaybackException.isUnknownContainer() =
        errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED

    private fun loadControl(buffering: Buffering): DefaultLoadControl {
        val durations = BufferDurations.of(buffering)
        return DefaultLoadControl
            .Builder()
            .setBufferDurationsMs(durations.minMs, durations.maxMs, durations.startMs, durations.resumeMs)
            .build()
    }
}
