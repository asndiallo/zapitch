package app.zapitch.tv

import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.zapitch.tv.player.renderers
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Providers often send AC-3, E-AC-3, DTS or MP2 sound, which many TVs and boxes can't decode, so channels would play
 * without sound. The emulator has none of these decoders either, so these pass only through FFmpeg.
 *
 * The clips are a second of tone in MPEG-TS, made with FFmpeg. In `dts.ts` the sound is labelled as broadcasters
 * label it, stream type 6 with a DTS descriptor, rather than as FFmpeg does, which Media3 ignores by default.
 */
@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class AudioFormatsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun ac3PlaysWithSound() = assertAudioPlays("ac3")

    @Test
    fun eac3PlaysWithSound() = assertAudioPlays("eac3")

    @Test
    fun dtsPlaysWithSound() = assertAudioPlays("dts")

    @Test
    fun mp2PlaysWithSound() = assertAudioPlays("mp2")

    private fun assertAudioPlays(name: String) {
        val ready = CountDownLatch(1)
        var error: PlaybackException? = null
        var audioSupported = false
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            player = ExoPlayer.Builder(instrumentation.targetContext, renderers(instrumentation.targetContext)).build()
            player.addListener(
                object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            audioSupported = player.currentTracks.isTypeSupported(C.TRACK_TYPE_AUDIO)
                            ready.countDown()
                        }
                    }

                    override fun onPlayerError(e: PlaybackException) {
                        error = e
                        ready.countDown()
                    }
                },
            )
            player.setMediaItem(MediaItem.fromUri(clip(name).toUri()))
            player.prepare()
        }
        try {
            assertTrue("$name didn't get ready", ready.await(10, TimeUnit.SECONDS))
            assertNull(error)
            assertTrue("$name has no sound", audioSupported)
        } finally {
            instrumentation.runOnMainSync { player.release() }
        }
    }

    /** The clips are in the test's own APK, which the player, given the app's context, can't read. */
    private fun clip(name: String): File =
        File(instrumentation.targetContext.cacheDir, "$name.ts").also { file ->
            instrumentation.context.assets.open("audio/$name.ts").use { input ->
                file.outputStream().use { input.copyTo(it) }
            }
        }
}
