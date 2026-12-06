package app.zapitch.tv

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.AssetDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.zapitch.domain.model.Buffering
import app.zapitch.domain.model.LivePause
import app.zapitch.tv.player.LivePlayer
import app.zapitch.tv.player.SystemControls
import app.zapitch.tv.player.ondemand.OnDemandPlayer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference

/** What the TV's controls, the assistant and other apps can do to a player, through its media session and the sound. */
@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class SystemControlsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val audio = context.getSystemService(AudioManager::class.java)
    private val otherApp =
        AudioFocusRequest
            .Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .build()
    private val releases = mutableListOf<() -> Unit>()

    @After
    fun releaseAll() {
        audio.abandonAudioFocusRequest(otherApp)
        onMain { releases.forEach { it() } }
    }

    private fun <T> onMain(block: () -> T): T {
        val result = AtomicReference<T>()
        instrumentation.runOnMainSync { result.set(block()) }
        return result.get()
    }

    private fun until(
        what: String,
        check: () -> Boolean,
    ) {
        val until = System.currentTimeMillis() + 10_000
        while (!onMain(check) && System.currentTimeMillis() < until) Thread.sleep(50)
        assertTrue(what, onMain(check))
    }

    /** A test pattern with a tone, played over and over, as a channel or a film is. */
    private fun ExoPlayer.playSample() {
        val item = MediaItem.fromUri("asset:///video/timeshift.ts")
        // The test's own assets: its context has no application context, which DefaultDataSource needs.
        setMediaSource(
            ProgressiveMediaSource.Factory { AssetDataSource(instrumentation.context) }.createMediaSource(item),
        )
        repeatMode = Player.REPEAT_MODE_ALL
        playWhenReady = true
        prepare()
    }

    @Test
    fun liveTvIsPlayedAndPausedTheWayTheLivePlayerDoesWithoutSeeking() {
        val calls = mutableListOf<String>()
        val controls =
            onMain {
                val player = ExoPlayer.Builder(context).build().also { releases += it::release }
                SystemControls(player, seekable = false, onPlay = { calls += "play" }, onPause = { calls += "pause" })
            }
        onMain {
            controls.pause()
            controls.play()
        }
        assertEquals(listOf("pause", "play"), calls)
        onMain {
            assertTrue(controls.isCommandAvailable(Player.COMMAND_PLAY_PAUSE))
            assertFalse(controls.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
            assertFalse(controls.isCommandAvailable(Player.COMMAND_SEEK_FORWARD))
            // What to play is the app's to choose, not the system's.
            assertFalse(controls.isCommandAvailable(Player.COMMAND_STOP))
            assertFalse(controls.isCommandAvailable(Player.COMMAND_SET_MEDIA_ITEM))
        }
    }

    @Test
    fun aFilmCanBeSoughtFromTheTvsControls() {
        val controls =
            onMain {
                val player = ExoPlayer.Builder(context).build().also { releases += it::release }
                player.playSample()
                SystemControls(player, seekable = true)
            }
        // A film can be sought once it's known.
        until("ready") { controls.playbackState == Player.STATE_READY }
        onMain {
            assertTrue(controls.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
            assertFalse(controls.isCommandAvailable(Player.COMMAND_STOP))
        }
    }

    @Test
    fun aChannelPausedByAnotherAppShowsPausedAndPlaysAgainOnPlay() {
        val live =
            onMain {
                LivePlayer(context, Buffering.Fast, LivePause.Off, requestStream = {}).also {
                    releases += it::release
                    it.player.playSample()
                }
            }
        until("plays") { live.player.isPlaying }
        audio.requestAudioFocus(otherApp)
        until("paused") { live.pause.value.paused }
        assertFalse(onMain { live.player.playWhenReady })
        onMain { live.resume() }
        until("plays again") { live.player.isPlaying }
        assertFalse(onMain { live.pause.value.paused })
    }

    @Test
    fun aFilmPausesWhenAnotherAppTakesTheSound() {
        val film =
            onMain {
                OnDemandPlayer(context, requestStream = {}, onEnded = {}).also {
                    releases += it::release
                    it.player.playSample()
                }
            }
        until("plays") { film.player.isPlaying }
        audio.requestAudioFocus(otherApp)
        until("paused") { film.paused.value }
    }
}
