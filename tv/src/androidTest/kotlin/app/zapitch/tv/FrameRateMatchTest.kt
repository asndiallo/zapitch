package app.zapitch.tv

import android.graphics.SurfaceTexture
import android.view.Surface
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.tv.player.DisplayModeSwitcher
import app.zapitch.tv.player.FrameRateMatcher
import app.zapitch.tv.ui.settings.PlaybackPane
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Real clips through ExoPlayer: the emulator has one display mode, so the switch itself is recorded, not made. */
@RunWith(AndroidJUnit4::class)
class FrameRateMatchTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private class Recorder : DisplayModeSwitcher {
        val asked = CopyOnWriteArrayList<Float>()
        var restored = 0
        var latch = CountDownLatch(1)

        override fun switchFor(frameRate: Float) {
            asked += frameRate
            latch.countDown()
        }

        override fun restore() {
            restored++
        }
    }

    @Test
    fun theSettingOnlyShowsWhereTheRefreshRateCanChange() {
        var canMatch by mutableStateOf(false)
        compose.setContent { PlaybackPane(PlaybackSettings(), {}, {}, {}, {}, {}, {}, {}, {}, {}, canMatch, {}, false) }
        compose.onNodeWithText("Match frame rate").assertDoesNotExist()
        canMatch = true
        compose.onNodeWithText("Match frame rate").assertExists()
    }

    private fun clip(name: String): MediaItem {
        val file = File(context.cacheDir, "frame-rate-$name")
        instrumentation.context.assets.open("video/$name").use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        return MediaItem.fromUri(file.toUri())
    }

    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

    @Test
    fun asksOncePerStreamForItsFrameRateAndGivesTheChoiceBack() {
        val recorder = Recorder()
        lateinit var player: ExoPlayer
        lateinit var matcher: FrameRateMatcher
        val texture = SurfaceTexture(false)
        val surface = Surface(texture)
        onMain {
            player = ExoPlayer.Builder(context).build()
            player.setVideoSurface(surface)
            matcher = FrameRateMatcher(player, recorder)
            player.setMediaItem(clip("50.ts"))
            player.prepare()
            player.play()
        }
        assertEquals(true, recorder.latch.await(15, TimeUnit.SECONDS))
        recorder.latch = CountDownLatch(1)
        onMain {
            player.setMediaItem(clip("25.ts"))
            player.prepare()
        }
        assertEquals(true, recorder.latch.await(15, TimeUnit.SECONDS))
        onMain {
            matcher.release()
            player.release()
        }
        surface.release()
        texture.release()
        assertEquals(listOf(50f, 25f), recorder.asked.toList())
        assertEquals(1, recorder.restored)
    }
}
