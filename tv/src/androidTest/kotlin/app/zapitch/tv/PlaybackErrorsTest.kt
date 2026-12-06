package app.zapitch.tv

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.AssetDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.tv.player.failure
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Whose fault a failed stream is: the person sees it, and it decides whether asking again can help. */
@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class PlaybackErrorsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val assets = InstrumentationRegistry.getInstrumentation().context

    @Test
    fun aPageSentInsteadOfVideoIsTheProvidersNotTheTvs() {
        // What providers send for a channel that's down, found on a real one.
        val error = errorOf("asset:///page/not-available.html")
        assertEquals(error.errorCodeName, PlaybackFailure.NotVideo, error.failure())
    }

    @Test
    fun aDecoderTheTvLacksIsTheTvs() {
        val error = PlaybackException("No decoder", null, PlaybackException.ERROR_CODE_DECODER_INIT_FAILED)
        assertEquals(PlaybackFailure.Unplayable, error.failure())
    }

    private fun errorOf(uri: String): PlaybackException {
        val failed = AtomicReference<PlaybackException>()
        val done = CountDownLatch(1)
        val player = AtomicReference<ExoPlayer>()
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val source =
                ProgressiveMediaSource
                    .Factory { AssetDataSource(assets) }
                    .createMediaSource(MediaItem.fromUri(uri))
            player.set(
                ExoPlayer.Builder(context).build().apply {
                    addListener(
                        object : Player.Listener {
                            override fun onPlayerError(error: PlaybackException) {
                                failed.set(error)
                                done.countDown()
                            }
                        },
                    )
                    setMediaSource(source)
                    prepare()
                },
            )
        }
        done.await(10, TimeUnit.SECONDS)
        InstrumentationRegistry.getInstrumentation().runOnMainSync { player.get().release() }
        return failed.get()
    }
}
