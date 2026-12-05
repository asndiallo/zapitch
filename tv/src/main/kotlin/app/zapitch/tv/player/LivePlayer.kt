package app.zapitch.tv.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.zapitch.domain.model.Buffering
import app.zapitch.domain.model.LivePause
import app.zapitch.domain.model.StreamHeaders
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.playback.BufferPlan
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.PlaybackStatus
import app.zapitch.tv.player.timeshift.KeptExtractors
import app.zapitch.tv.player.timeshift.TimeShiftDataSource
import app.zapitch.tv.player.timeshift.TimeShiftRecorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns one ExoPlayer, so at most one provider connection is open at a time. To be paused, live TV is kept by a
 * [TimeShiftRecorder], which then holds that connection while the player reads what it kept.
 */
@OptIn(UnstableApi::class)
class LivePlayer(
    private val context: Context,
    buffering: Buffering,
    private val livePause: LivePause,
    private val requestStream: () -> Unit,
) {
    private val session =
        PlaybackSession(
            context,
            loadControl(BufferPlan.streaming(buffering), local = BufferPlan.kept(buffering)),
            requestStream,
            // A live stream that ends has been dropped by the server.
            onEnded = { recover(PlaybackFailure.Interrupted) },
            onError = { this@LivePlayer.onError(it) },
        )
    private var current: StreamLocation? = null
    private var about = MediaMetadata.EMPTY
    private var triedAsHls = false
    private var recorder: TimeShiftRecorder? = null

    val status: StateFlow<PlaybackStatus> = session.status

    private val _pause = MutableStateFlow(LivePauseState())
    val pause: StateFlow<LivePauseState> = _pause.asStateFlow()

    val player: ExoPlayer = session.player

    val tracks: TrackChoice = session.tracks

    init {
        player.addListener(
            object : Player.Listener {
                override fun onPlayWhenReadyChanged(
                    playWhenReady: Boolean,
                    reason: Int,
                ) {
                    // Another app took the sound, or headphones went: paused as if asked, so play carries on.
                    if (!playWhenReady && reason in PAUSED_FROM_OUTSIDE) {
                        _pause.value = _pause.value.copy(paused = true)
                    }
                }
            },
        )
        session.announce(SystemControls(player, seekable = false, onPlay = ::resume, onPause = ::pause))
    }

    /** Plays [location], shown to the TV's controls as [title]. Unless it answers a reconnect, it starts afresh. */
    fun open(
        location: StreamLocation,
        title: String,
    ) {
        session.opening()
        current = location
        about = MediaMetadata.Builder().setTitle(title).build()
        triedAsHls = false
        closeRecorder()
        _pause.value = LivePauseState(available = livePause == LivePause.WhenPaused)
        if (livePause == LivePause.Always) record(location) else playDirectly(location)
    }

    /** Frees the provider connection, for example while the next channel is being found. */
    fun stop() {
        current = null
        closeRecorder()
        session.stop()
        _pause.value = LivePauseState()
    }

    fun retry() {
        stop()
        requestStream()
    }

    fun release() {
        closeRecorder()
        session.release()
    }

    fun togglePause() = if (_pause.value.paused) resume() else pause()

    fun pause() {
        val state = _pause.value
        val location = current
        if (!state.available || state.paused) return
        _pause.value = state.copy(paused = true)
        if (recorder != null) {
            player.pause()
        } else if (location != null) {
            // Kept from now on, so it carries on from about here.
            record(location)
        }
    }

    fun resume() {
        _pause.value = _pause.value.copy(paused = false)
        // Played directly, it's paused only when another app took the sound.
        player.play()
    }

    /** Back to what's on now. Only kept while paused, it plays from the provider again and writes no more. */
    fun goLive() {
        val location = current ?: return
        _pause.value = _pause.value.copy(paused = false)
        if (livePause == LivePause.WhenPaused) {
            closeRecorder()
            playDirectly(location)
        } else {
            recorder?.liveMicros()?.let { player.seekTo(it / 1_000) }
            player.play()
        }
    }

    /** How far behind what's on now playback is, or 0 when it's live. */
    fun behindMillis(): Long {
        val kept = recorder ?: return 0
        if (player.currentTimeline.isEmpty) return 0
        return (kept.newestMicros / 1_000 - player.currentPosition).coerceAtLeast(0)
    }

    private fun onError(error: PlaybackException) {
        val location = current
        if (recorder == null && location != null && !triedAsHls && error.isUnknownContainer()) {
            // Many links hide that they're HLS playlists, so the address alone can't tell.
            triedAsHls = true
            start(item(location.url).setMimeType(MimeTypes.APPLICATION_M3U8).build(), location.headers)
        } else {
            recover(error.failure())
        }
    }

    private fun playDirectly(location: StreamLocation) {
        start(item(location.url).build(), location.headers)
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

    /** Hands the connection to a recorder, and plays what it keeps once there's some. */
    private fun record(location: StreamLocation) {
        // The player lets go of the connection first.
        player.stop()
        player.clearMediaItems()
        recorder?.close()
        lateinit var created: TimeShiftRecorder
        val listener =
            object : TimeShiftRecorder.Listener {
                override fun onReady() {
                    if (recorder === created) playKept(created)
                }

                override fun onNotRecordable() {
                    if (recorder !== created) return
                    recorder = null
                    _pause.value = LivePauseState()
                    playDirectly(location)
                }

                override fun onFailed(failure: PlaybackFailure) {
                    if (recorder === created) recover(failure)
                }
            }
        created =
            TimeShiftRecorder(
                directory = TimeShiftRecorder.newDirectory(context.cacheDir),
                source = StreamSources.http(location.headers).createDataSource(),
                spec = DataSpec(location.url.toUri()),
                listener = listener,
            )
        recorder = created
        created.start()
    }

    private fun playKept(kept: TimeShiftRecorder) {
        // As a channel played directly, but from what the recorder keeps.
        val source =
            DefaultMediaSourceFactory(TimeShiftDataSource.Factory(kept), KeptExtractors(kept))
                .setLoadErrorHandlingPolicy(NoHiddenRetries())
                .createMediaSource(item(TimeShiftDataSource.uri.toString()).build())
        player.setMediaSource(source)
        player.playWhenReady = !_pause.value.paused
        player.prepare()
        _pause.value = _pause.value.copy(available = true)
    }

    private fun closeRecorder() {
        recorder?.close()
        recorder = null
    }

    private fun recover(failure: PlaybackFailure) {
        closeRecorder()
        _pause.value = _pause.value.copy(paused = false)
        session.fail(failure)
    }

    private fun item(uri: String) = MediaItem.Builder().setUri(uri).setMediaMetadata(about)

    private fun PlaybackException.isUnknownContainer() =
        errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED

    private companion object {
        val PAUSED_FROM_OUTSIDE =
            setOf(
                Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS,
                Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY,
            )
    }
}
