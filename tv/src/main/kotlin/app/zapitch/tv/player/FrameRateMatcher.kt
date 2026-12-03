package app.zapitch.tv.player

import android.media.MediaFormat
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.video.VideoFrameMetadataListener
import app.zapitch.domain.playback.FrameRateEstimate
import app.zapitch.domain.playback.StandardFrameRates

/**
 * Finds each stream's frame rate, from its format or else its first frames, and asks [switcher] once per stream. After
 * that, frames cost one check. Frames arrive on the playback thread; the switch happens on the main one.
 */
@OptIn(UnstableApi::class)
class FrameRateMatcher(
    private val player: ExoPlayer,
    private val switcher: DisplayModeSwitcher,
) : Player.Listener,
    VideoFrameMetadataListener {
    private val main = Handler(Looper.getMainLooper())
    private val estimate = FrameRateEstimate()

    @Volatile private var restart = false

    @Volatile private var decided = false
    private var released = false

    init {
        player.addListener(this)
        player.setVideoFrameMetadataListener(this)
    }

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        restart = true
        decided = false
    }

    override fun onVideoFrameAboutToBeRendered(
        presentationTimeUs: Long,
        releaseTimeNs: Long,
        format: Format,
        mediaFormat: MediaFormat?,
    ) {
        if (restart) {
            estimate.reset()
            restart = false
        }
        if (decided) return
        val rate = StandardFrameRates.near(format.frameRate) ?: estimate.add(presentationTimeUs) ?: return
        decided = true
        main.post { if (!released) switcher.switchFor(rate) }
    }

    fun release() {
        released = true
        main.removeCallbacksAndMessages(null)
        player.removeListener(this)
        player.clearVideoFrameMetadataListener(this)
        switcher.restore()
    }
}
