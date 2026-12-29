package app.zapitch.core

import app.zapitch.domain.model.Buffering
import app.zapitch.domain.model.LivePause
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.model.WhileBrowsing
import kotlin.test.Test
import kotlin.test.assertEquals

class StoredPlaybackSettingsTest {
    private class MemoryFile : SettingsFile {
        val values = mutableMapOf<String, Any>()

        override fun string(key: String) = values[key] as? String

        override fun boolean(key: String) = values[key] as? Boolean

        override fun write(
            strings: Map<String, String>,
            booleans: Map<String, Boolean>,
        ) {
            values += strings
            values += booleans
        }
    }

    @Test
    fun nothingSavedIsTheDefaults() {
        assertEquals(PlaybackSettings(), StoredPlaybackSettings(MemoryFile()).settings.value)
    }

    @Test
    fun aChangeIsKeptForTheNextStart() {
        val file = MemoryFile()
        val changed =
            PlaybackSettings(
                livePause = LivePause.WhenPaused,
                autoplayNext = false,
                homeScreenRow = false,
                whileBrowsing = WhileBrowsing.ThirtyMinutes,
            )
        StoredPlaybackSettings(file).update(changed)
        assertEquals(changed, StoredPlaybackSettings(file).settings.value)
    }

    @Test
    fun keepsTheNamesAndroidAlreadySavedUnder() {
        val file = MemoryFile()
        file.values += mapOf("buffering" to "Stable", "live-pause" to "Off", "autoplay-next" to false)
        val settings = StoredPlaybackSettings(file).settings.value
        assertEquals(Buffering.Stable, settings.buffering)
        assertEquals(LivePause.Off, settings.livePause)
        assertEquals(false, settings.autoplayNext)
    }

    @Test
    fun aValueThisVersionDoesntKnowIsTheDefault() {
        val file = MemoryFile()
        file.values["buffering"] = "Turbo"
        assertEquals(PlaybackSettings().buffering, StoredPlaybackSettings(file).settings.value.buffering)
    }
}
