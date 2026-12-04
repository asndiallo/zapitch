package app.zapitch.tv.platform

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.port.PlaybackSettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PreferencesPlaybackSettings(
    context: Context,
) : PlaybackSettingsStore {
    private val preferences = context.getSharedPreferences("playback", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    override val settings: StateFlow<PlaybackSettings> = _settings.asStateFlow()

    override fun update(settings: PlaybackSettings) {
        preferences.edit {
            putString(BUFFERING, settings.buffering.name)
            putString(LIVE_PAUSE, settings.livePause.name)
            putString(FORMAT, settings.format.name)
            putBoolean(GROUP_QUALITIES, settings.groupQualities)
            putString(GUIDE_DOWNLOAD, settings.guideDownload.name)
            putBoolean(AUTOPLAY_NEXT, settings.autoplayNext)
            putString(PICTURE, settings.picture.name)
            putBoolean(MATCH_FRAME_RATE, settings.matchFrameRate)
        }
        _settings.value = settings
    }

    private fun load(): PlaybackSettings {
        val defaults = PlaybackSettings()
        return PlaybackSettings(
            buffering = preferences.enumOr(BUFFERING, defaults.buffering),
            livePause = preferences.enumOr(LIVE_PAUSE, defaults.livePause),
            format = preferences.enumOr(FORMAT, defaults.format),
            groupQualities = preferences.getBoolean(GROUP_QUALITIES, defaults.groupQualities),
            guideDownload = preferences.enumOr(GUIDE_DOWNLOAD, defaults.guideDownload),
            autoplayNext = preferences.getBoolean(AUTOPLAY_NEXT, defaults.autoplayNext),
            picture = preferences.enumOr(PICTURE, defaults.picture),
            matchFrameRate = preferences.getBoolean(MATCH_FRAME_RATE, defaults.matchFrameRate),
        )
    }

    private inline fun <reified T : Enum<T>> SharedPreferences.enumOr(
        key: String,
        default: T,
    ): T {
        val name = getString(key, null)
        return enumValues<T>().firstOrNull { it.name == name } ?: default
    }

    private companion object {
        const val BUFFERING = "buffering"
        const val LIVE_PAUSE = "live-pause"
        const val FORMAT = "format"
        const val GUIDE_DOWNLOAD = "guide-download"
        const val GROUP_QUALITIES = "group-qualities"
        const val AUTOPLAY_NEXT = "autoplay-next"
        const val PICTURE = "picture"
        const val MATCH_FRAME_RATE = "match-frame-rate"
    }
}
