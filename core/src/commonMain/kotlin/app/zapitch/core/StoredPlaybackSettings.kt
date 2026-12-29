package app.zapitch.core

import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.port.PlaybackSettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Playback settings kept in [file] under the same names on every platform. A setting missing or of a value this version
 * doesn't know is its default.
 */
public class StoredPlaybackSettings(
    private val file: SettingsFile,
) : PlaybackSettingsStore {
    private val _settings = MutableStateFlow(load())
    override val settings: StateFlow<PlaybackSettings> = _settings.asStateFlow()

    override fun update(settings: PlaybackSettings) {
        file.write(
            strings =
                mapOf(
                    BUFFERING to settings.buffering.name,
                    LIVE_PAUSE to settings.livePause.name,
                    FORMAT to settings.format.name,
                    GUIDE_DOWNLOAD to settings.guideDownload.name,
                    PICTURE to settings.picture.name,
                    WHILE_BROWSING to settings.whileBrowsing.name,
                ),
            booleans =
                mapOf(
                    GROUP_QUALITIES to settings.groupQualities,
                    AUTOPLAY_NEXT to settings.autoplayNext,
                    MATCH_FRAME_RATE to settings.matchFrameRate,
                    HOME_SCREEN_ROW to settings.homeScreenRow,
                ),
        )
        _settings.value = settings
    }

    private fun load(): PlaybackSettings {
        val defaults = PlaybackSettings()
        return PlaybackSettings(
            buffering = enumOr(BUFFERING, defaults.buffering),
            livePause = enumOr(LIVE_PAUSE, defaults.livePause),
            format = enumOr(FORMAT, defaults.format),
            groupQualities = file.boolean(GROUP_QUALITIES) ?: defaults.groupQualities,
            guideDownload = enumOr(GUIDE_DOWNLOAD, defaults.guideDownload),
            autoplayNext = file.boolean(AUTOPLAY_NEXT) ?: defaults.autoplayNext,
            picture = enumOr(PICTURE, defaults.picture),
            matchFrameRate = file.boolean(MATCH_FRAME_RATE) ?: defaults.matchFrameRate,
            whileBrowsing = enumOr(WHILE_BROWSING, defaults.whileBrowsing),
            homeScreenRow = file.boolean(HOME_SCREEN_ROW) ?: defaults.homeScreenRow,
        )
    }

    private inline fun <reified T : Enum<T>> enumOr(
        key: String,
        default: T,
    ): T {
        val name = file.string(key)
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
        const val WHILE_BROWSING = "while-browsing"
        const val MATCH_FRAME_RATE = "match-frame-rate"
        const val HOME_SCREEN_ROW = "home-screen-row"
    }
}
