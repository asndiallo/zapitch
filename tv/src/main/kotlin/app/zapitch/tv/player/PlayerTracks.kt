package app.zapitch.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import java.util.Locale

data class PlayerTrack(
    val type: Int,
    val group: TrackGroup,
    val index: Int,
    /** Its language and the stream's own name for it, as far as the stream says. */
    val label: String,
    val selected: Boolean,
    /** An IETF tag, if the stream says. */
    val language: String? = null,
    /** Its sound channels, or [Format.NO_VALUE]: named on screen, in the user's words. */
    val channels: Int = Format.NO_VALUE,
)

/** The audio and subtitles of a file that this device can play. */
data class PlayerTracks(
    val audio: List<PlayerTrack> = emptyList(),
    val subtitles: List<PlayerTrack> = emptyList(),
    /** The file has sound, but in a form this device can't play. */
    val audioUnsupported: Boolean = false,
) {
    val offersChoice: Boolean get() = audio.size > 1 || subtitles.isNotEmpty()

    companion object {
        fun of(tracks: Tracks): PlayerTracks {
            val audio = playable(tracks, C.TRACK_TYPE_AUDIO)
            return PlayerTracks(
                audio = audio,
                subtitles = playable(tracks, C.TRACK_TYPE_TEXT),
                audioUnsupported = audio.isEmpty() && tracks.groups.any { it.type == C.TRACK_TYPE_AUDIO },
            )
        }

        private fun playable(
            tracks: Tracks,
            type: Int,
        ): List<PlayerTrack> =
            tracks.groups.filter { it.type == type }.flatMap { group ->
                (0 until group.length).filter(group::isTrackSupported).map { index ->
                    val format = group.getTrackFormat(index)
                    PlayerTrack(
                        type = type,
                        group = group.mediaTrackGroup,
                        index = index,
                        label = label(format),
                        selected = group.isTrackSelected(index),
                        language = format.language?.takeIf { it != C.LANGUAGE_UNDETERMINED },
                        channels = format.channelCount,
                    )
                }
            }

        @OptIn(UnstableApi::class)
        private fun label(format: Format): String {
            val language = format.language?.takeIf { it != C.LANGUAGE_UNDETERMINED }
            val parts =
                listOfNotNull(
                    language?.let { Locale.forLanguageTag(it).displayLanguage },
                    format.label,
                )
            return parts.distinct().joinToString(SEPARATOR)
        }

        const val SEPARATOR = "  ·  "
    }
}
