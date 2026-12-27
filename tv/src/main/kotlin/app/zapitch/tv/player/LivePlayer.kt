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
import app.zapitch.domain.playback.KeptLive
import app.zapitch.domain.playback.LivePauseState
import app.zapitch.domain.playback.LiveSession
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.PlaybackStatus
import app.zapitch.domain.port.LiveEngine
import app.zapitch.tv.player.timeshift.KeptExtractors
import app.zapitch.tv.player.timeshift.TimeShiftDataSource
import app.zapitch.tv.player.timeshift.TimeShiftRecorder
import kotlinx.coroutines.flow.StateFlow

/**
 * Owns one ExoPlayer, so at most one provider connection is open at a time. To be paused, live TV is kept by a
 * [TimeShiftRecorder], which then holds that connection while the player reads what it kept. When to keep it, and
 * what to play, is [LiveSession]'s to say.
 */
@OptIn(UnstableApi::class)
class LivePlayer(
    private val context: Context,
    buffering: Buffering,
    livePause: LivePause,
    private val requestStream: () -> Unit,
) {
    private val session =
        PlaybackSession(
            context,
            loadControl(BufferPlan.streaming(buffering), local = BufferPlan.kept(buffering)),
            requestStream,
            onEnded = { live.ended() },
            onError = { live.failed(it.failure(), unknownContainer = it.isUnknownContainer()) },
        )
    private var about = MediaMetadata.EMPTY
    private var recorder: TimeShiftRecorder? = null

    private val live = LiveSession(livePause, Engine())

    val status: StateFlow<PlaybackStatus> = session.status

    val pause: StateFlow<LivePauseState> = live.pause

    val player: ExoPlayer = session.player

    val tracks: TrackChoice = session.tracks

    init {
        player.addListener(
            object : Player.Listener {
                override fun onPlayWhenReadyChanged(
                    playWhenReady: Boolean,
                    reason: Int,
                ) {
                    if (!playWhenReady && reason in PAUSED_FROM_OUTSIDE) live.pausedFromOutside()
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
        about = MediaMetadata.Builder().setTitle(title).build()
        live.open(location)
    }

    /** Frees the provider connection, for example while the next channel is being found. */
    fun stop() = live.stop()

    fun retry() {
        stop()
        requestStream()
    }

    fun release() {
        closeRecorder()
        session.release()
    }

    fun togglePause() = live.togglePause()

    fun pause() = live.pause()

    fun resume() = live.resume()

    fun goLive() = live.goLive()

    fun seekTo(positionMillis: Long) = live.seekTo(positionMillis)

    /** Where playback is in what's kept, or null when nothing is. */
    fun kept(): KeptLive? {
        val kept = recorder ?: return null
        val oldest = kept.oldestMicros() ?: return null
        if (player.currentTimeline.isEmpty) return null
        return KeptLive(oldest / 1_000, player.currentPosition, kept.newestMicros / 1_000)
    }

    private fun closeRecorder() {
        recorder?.close()
        recorder = null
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

    private fun item(uri: String) = MediaItem.Builder().setUri(uri).setMediaMetadata(about)

    private fun PlaybackException.isUnknownContainer() =
        errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED

    /** What [live] asks of ExoPlayer and the recorder. */
    private inner class Engine : LiveEngine {
        override fun playDirectly(
            location: StreamLocation,
            asHls: Boolean,
        ) {
            val item = item(location.url)
            if (asHls) item.setMimeType(MimeTypes.APPLICATION_M3U8)
            start(item.build(), location.headers)
        }

        override fun record(
            location: StreamLocation,
            recording: Long,
        ) {
            // The player lets go of the connection first.
            player.stop()
            player.clearMediaItems()
            closeRecorder()
            val listener =
                object : TimeShiftRecorder.Listener {
                    override fun onReady() = live.keptReady(recording)

                    override fun onNotRecordable() = live.notRecordable(recording)

                    override fun onFailed(failure: PlaybackFailure) = live.recordingFailed(recording, failure)
                }
            recorder =
                TimeShiftRecorder(
                    directory = TimeShiftRecorder.newDirectory(context.cacheDir),
                    source = StreamSources.http(location.headers).createDataSource(),
                    spec = DataSpec(location.url.toUri()),
                    listener = listener,
                ).also { it.start() }
        }

        override fun playKept(
            recording: Long,
            playWhenReady: Boolean,
        ) {
            val kept = recorder ?: return
            // As a channel played directly, but from what the recorder keeps.
            val source =
                DefaultMediaSourceFactory(TimeShiftDataSource.Factory(kept), KeptExtractors(kept))
                    .setLoadErrorHandlingPolicy(NoHiddenRetries())
                    .createMediaSource(item(TimeShiftDataSource.uri.toString()).build())
            player.setMediaSource(source)
            player.playWhenReady = playWhenReady
            player.prepare()
        }

        override fun closeRecorder() = this@LivePlayer.closeRecorder()

        override fun play() = player.play()

        override fun pause() = player.pause()

        override fun seekTo(positionMillis: Long) {
            // Later than the newest segment's start, there may be nothing to play yet.
            val live = recorder?.liveMicros() ?: return
            player.seekTo(positionMillis.coerceAtMost(live / 1_000))
        }

        override fun seekToLive() {
            recorder?.liveMicros()?.let { player.seekTo(it / 1_000) }
        }

        override fun stop() = session.stop()

        override fun fail(failure: PlaybackFailure) = session.fail(failure)
    }

    private companion object {
        val PAUSED_FROM_OUTSIDE =
            setOf(
                Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS,
                Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY,
            )
    }
}
