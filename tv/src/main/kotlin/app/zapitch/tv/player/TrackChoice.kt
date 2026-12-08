package app.zapitch.tv.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import app.zapitch.domain.playback.MediaTrack
import app.zapitch.domain.playback.MediaTracks
import app.zapitch.domain.playback.TrackKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * The audio and subtitles of what [player] plays, and choosing among them. A choice also becomes the preferred
 * language, so the next channel or episode starts in it while the player is open.
 *
 * A track's id is its group's place in the player's tracks and its own place in the group.
 */
class TrackChoice(
    private val player: Player,
) : Player.Listener {
    private val _tracks = MutableStateFlow(MediaTracks())
    val tracks: StateFlow<MediaTracks> = _tracks.asStateFlow()

    private var groups: List<Tracks.Group> = emptyList()

    init {
        player.addListener(this)
    }

    override fun onTracksChanged(tracks: Tracks) {
        groups = tracks.groups
        val audio = playable(TrackKind.Audio)
        _tracks.value =
            MediaTracks(
                audio = audio,
                subtitles = playable(TrackKind.Subtitles),
                audioUnsupported = audio.isEmpty() && groups.any { it.type == C.TRACK_TYPE_AUDIO },
            )
    }

    fun select(track: MediaTrack) {
        val (groupAt, index) = track.id.split(':').map(String::toInt)
        // Listed from tracks since replaced: what was chosen is no longer there.
        val group = groups.getOrNull(groupAt)?.takeIf { it.type == track.kind.type } ?: return
        val language = track.language
        player.trackSelectionParameters =
            player.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(group.type, false)
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index))
                .apply {
                    if (language != null) {
                        when (track.kind) {
                            TrackKind.Audio -> setPreferredAudioLanguage(language)
                            TrackKind.Subtitles -> setPreferredTextLanguage(language)
                        }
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

    private fun playable(kind: TrackKind): List<MediaTrack> =
        groups.withIndex().filter { it.value.type == kind.type }.flatMap { (groupAt, group) ->
            (0 until group.length).filter(group::isTrackSupported).map { index ->
                val format = group.getTrackFormat(index)
                val language = format.language?.takeIf { it != C.LANGUAGE_UNDETERMINED }
                MediaTrack(
                    kind = kind,
                    id = "$groupAt:$index",
                    selected = group.isTrackSelected(index),
                    language = language,
                    languageName = language?.let { Locale.forLanguageTag(it).displayLanguage }?.ifEmpty { null },
                    name = format.label,
                    channels = format.channelCount.takeIf { it != Format.NO_VALUE },
                )
            }
        }

    private val TrackKind.type: Int
        get() =
            when (this) {
                TrackKind.Audio -> C.TRACK_TYPE_AUDIO
                TrackKind.Subtitles -> C.TRACK_TYPE_TEXT
            }
}
