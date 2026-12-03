package app.zapitch.tv.player

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The audio and subtitles of what [player] plays, and choosing among them. A choice also becomes the preferred
 * language, so the next channel or episode starts in it while the player is open.
 */
class TrackChoice(
    private val player: Player,
) : Player.Listener {
    private val _tracks = MutableStateFlow(PlayerTracks())
    val tracks: StateFlow<PlayerTracks> = _tracks.asStateFlow()

    init {
        player.addListener(this)
    }

    override fun onTracksChanged(tracks: Tracks) {
        _tracks.value = PlayerTracks.of(tracks)
    }

    fun select(track: PlayerTrack) {
        val language = track.language
        player.trackSelectionParameters =
            player.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(track.type, false)
                .setOverrideForType(TrackSelectionOverride(track.group, track.index))
                .apply {
                    if (language != null) {
                        if (track.type == C.TRACK_TYPE_AUDIO) setPreferredAudioLanguage(language)
                        if (track.type == C.TRACK_TYPE_TEXT) setPreferredTextLanguage(language)
                    }
                }.build()
    }

    fun disableSubtitles() {
        player.trackSelectionParameters =
            player.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
    }
}
