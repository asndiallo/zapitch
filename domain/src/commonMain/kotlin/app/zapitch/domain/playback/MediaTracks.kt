package app.zapitch.domain.playback

public enum class TrackKind { Audio, Subtitles }

/** A sound or subtitle track of what plays, as the platform's player found it. */
public data class MediaTrack(
    val kind: TrackKind,
    /** How the player that listed it chooses it. Means nothing to any other player. */
    val id: String,
    val selected: Boolean,
    /** An IETF tag, if the stream says. */
    val language: String? = null,
    /** [language] in the person's own language. */
    val languageName: String? = null,
    /** The stream's own name for it, if it has one. */
    val name: String? = null,
    /** Its sound channels, if known: named on screen, in the person's words. */
    val channels: Int? = null,
) {
    /** Its language and the stream's own name for it, as far as the stream says. */
    val label: String get() = listOfNotNull(languageName, name).distinct().joinToString(MediaTracks.SEPARATOR)
}

/** The audio and subtitles of a file that this device can play. */
public data class MediaTracks(
    val audio: List<MediaTrack> = emptyList(),
    val subtitles: List<MediaTrack> = emptyList(),
    /** The file has sound, but in a form this device can't play. */
    val audioUnsupported: Boolean = false,
) {
    val offersChoice: Boolean get() = audio.size > 1 || subtitles.isNotEmpty()

    public companion object {
        public const val SEPARATOR: String = "  ·  "
    }
}
