package app.zapitch.tv.player

import android.app.PendingIntent
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.session.MediaSession
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.PlaybackRecovery
import app.zapitch.domain.playback.PlaybackStatus
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.atomic.AtomicInteger

/**
 * One ExoPlayer, so at most one provider connection, and what every player does with it: show its [status], and after
 * a failure ask for the stream again with [requestStream] when [recovery] says so. [onEnded] and [onError] are what
 * differs between players; an error is a failure to recover from unless [onError] says otherwise.
 *
 * It shares the sound as other apps expect: quieter or held while one speaks, paused when one takes over or headphones
 * are gone. Once [announce]d, the TV's controls and the assistant can act on it.
 */
@OptIn(UnstableApi::class)
internal class PlaybackSession(
    private val context: Context,
    loadControl: LoadControl,
    private val requestStream: () -> Unit,
    private val onEnded: () -> Unit,
    private val onError: PlaybackSession.(PlaybackException) -> Unit = { fail(it.failure()) },
    private val recovery: PlaybackRecovery = PlaybackRecovery(),
) : Player.Listener {
    private val handler = Handler(Looper.getMainLooper())

    val player: ExoPlayer =
        ExoPlayer
            .Builder(context, renderers(context))
            .setLoadControl(loadControl)
            .setAudioAttributes(MEDIA, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { it.addListener(this) }

    private var media: MediaSession? = null

    val tracks = TrackChoice(player)

    val status: StateFlow<PlaybackStatus> = recovery.status

    /** Before a stream is opened: a reconnect still to come is no longer needed. */
    fun opening() {
        cancelReconnect()
        recovery.opening()
    }

    /** Frees the provider connection. */
    fun stop() {
        cancelReconnect()
        recovery.stopped()
        player.stop()
        player.clearMediaItems()
    }

    /** Lets the TV's controls, the assistant and media keys act on [controls], until [release]. */
    fun announce(controls: Player) {
        val builder = MediaSession.Builder(context, controls).setId("player-${sessions.incrementAndGet()}")
        // Choosing what plays on the TV's controls opens the app.
        val launch =
            context.packageManager.getLeanbackLaunchIntentForPackage(context.packageName)
                ?: context.packageManager.getLaunchIntentForPackage(context.packageName)
        launch?.let {
            builder.setSessionActivity(
                PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE),
            )
        }
        media = builder.build()
    }

    fun release() {
        cancelReconnect()
        media?.release()
        media = null
        player.release()
    }

    /** Lets go of the stream, and asks for it again later unless it has failed for good. */
    fun fail(failure: PlaybackFailure) {
        player.stop()
        recovery.failed(failure)?.let { handler.postDelayed(requestStream, it) }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        when (playbackState) {
            Player.STATE_READY -> recovery.ready()

            Player.STATE_BUFFERING -> recovery.buffering()

            Player.STATE_ENDED -> onEnded()

            // Idle follows an error or a stop, which are handled where they happen.
            else -> Unit
        }
    }

    override fun onPlayerError(error: PlaybackException) = onError(error)

    private fun cancelReconnect() = handler.removeCallbacksAndMessages(null)

    private companion object {
        val MEDIA: AudioAttributes =
            AudioAttributes
                .Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()

        /** Each session needs its own name while it lives, and the next screen's player can start first. */
        val sessions = AtomicInteger()
    }
}
