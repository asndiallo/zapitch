package app.zapitch.presentation.settings

import androidx.lifecycle.ViewModel
import app.zapitch.domain.model.Buffering
import app.zapitch.domain.model.GuideDownload
import app.zapitch.domain.model.LivePause
import app.zapitch.domain.model.PictureFit
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.WhileBrowsing
import app.zapitch.domain.port.PlaybackSettingsStore
import kotlinx.coroutines.flow.StateFlow

/** Playback settings belong to the TV, so every profile shares them. */
public class SettingsViewModel(
    private val store: PlaybackSettingsStore,
    /** What [nextPicture] goes through, for a screen on which some would look the same. */
    private val pictures: List<PictureFit> = PictureFit.entries,
) : ViewModel() {
    public val playback: StateFlow<PlaybackSettings> = store.settings

    public fun nextBuffering() {
        val current = playback.value
        store.update(current.copy(buffering = Buffering.entries.after(current.buffering)))
    }

    public fun nextLivePause(): Unit = chooseLivePause(LivePause.entries.after(playback.value.livePause))

    /** For a menu that lists them all, as on a Mac. */
    public fun chooseLivePause(livePause: LivePause) {
        store.update(playback.value.copy(livePause = livePause))
    }

    public fun nextFormat() {
        val current = playback.value
        store.update(current.copy(format = StreamFormat.entries.after(current.format)))
    }

    public fun nextGuideDownload() {
        val current = playback.value
        store.update(current.copy(guideDownload = GuideDownload.entries.after(current.guideDownload)))
    }

    public fun nextWhileBrowsing() {
        chooseWhileBrowsing(WhileBrowsing.entries.after(playback.value.whileBrowsing))
    }

    /** For a menu that lists them all, as on a Mac. */
    public fun chooseWhileBrowsing(kept: WhileBrowsing) {
        store.update(playback.value.copy(whileBrowsing = kept))
    }

    public fun nextPicture(): Unit = choosePicture(pictures.after(playback.value.picture))

    /** For a menu that lists them all, as on a Mac. */
    public fun choosePicture(picture: PictureFit) {
        store.update(playback.value.copy(picture = picture))
    }

    public fun toggleMatchFrameRate() {
        val current = playback.value
        store.update(current.copy(matchFrameRate = !current.matchFrameRate))
    }

    public fun toggleGroupQualities() {
        val current = playback.value
        store.update(current.copy(groupQualities = !current.groupQualities))
    }

    public fun toggleAutoplayNext() {
        val current = playback.value
        store.update(current.copy(autoplayNext = !current.autoplayNext))
    }

    public fun toggleHomeScreenRow() {
        val current = playback.value
        store.update(current.copy(homeScreenRow = !current.homeScreenRow))
    }

    private fun <T> List<T>.after(current: T): T = this[(indexOf(current) + 1) % size]
}
