package app.zapitch.tv

import android.graphics.SurfaceTexture
import android.view.Surface
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.zapitch.domain.playback.MediaTracks
import app.zapitch.tv.player.TrackChoice
import app.zapitch.tv.player.soundLayout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/** Real clips through ExoPlayer, each with English and French sound. */
@RunWith(AndroidJUnit4::class)
class TrackChoiceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun clip(name: String): MediaItem {
        val file = File(context.cacheDir, name)
        instrumentation.context.assets.open("video/$name").use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        return MediaItem.fromUri(file.toUri())
    }

    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun TrackChoice.awaitSound(): MediaTracks {
        val found = AtomicReference<MediaTracks>()
        repeat(150) {
            onMain { tracks.value.takeIf { it.audio.size == 2 }?.let(found::set) }
            found.get()?.let { return it }
            Thread.sleep(100)
        }
        error("No sound tracks")
    }

    private fun MediaTracks.selectedSound() = audio.single { it.selected }.label.substringBefore(" ")

    @Test
    fun aSoundsLayoutIsNamedInTheAppsOwnWords() {
        lateinit var player: ExoPlayer
        lateinit var choice: TrackChoice
        onMain {
            player = ExoPlayer.Builder(context).build()
            choice = TrackChoice(player)
            player.setMediaItem(clip("languages-a.ts"))
            player.prepare()
        }
        val english = choice.awaitSound().audio.first { it.language?.startsWith("en") == true }
        onMain { player.release() }
        // Mono sound: the name comes from strings.xml, so it's translated with the rest.
        assertEquals("English", english.label)
        assertEquals(context.getString(R.string.sound_mono), context.getString(soundLayout(english.channels)!!))
        assertEquals("Mono", context.getString(soundLayout(1)!!))
    }

    @Test
    fun aChosenLanguageCarriesOnToTheNextChannel() {
        lateinit var player: ExoPlayer
        lateinit var choice: TrackChoice
        val texture = SurfaceTexture(false)
        val surface = Surface(texture)
        onMain {
            player = ExoPlayer.Builder(context).build()
            player.setVideoSurface(surface)
            choice = TrackChoice(player)
            player.setMediaItem(clip("languages-a.ts"))
            player.prepare()
        }
        val first = choice.awaitSound()
        assertEquals("English", first.selectedSound())
        onMain { choice.select(first.audio.single { it.label.startsWith("French") }) }
        repeat(50) {
            if (choice.awaitSound().selectedSound() == "French") return@repeat
            Thread.sleep(100)
        }
        assertEquals("French", choice.awaitSound().selectedSound())
        // Another stream, so the choice of a track in the first one can't apply: only the language can.
        onMain {
            player.setMediaItem(clip("languages-b.ts"))
            player.prepare()
        }
        Thread.sleep(500)
        assertEquals("French", choice.awaitSound().selectedSound())
        onMain { player.release() }
        surface.release()
        texture.release()
    }
}
