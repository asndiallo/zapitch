package app.zapitch.domain.model

public data class PlaybackSettings(
    val buffering: Buffering = Buffering.Fast,
    val format: StreamFormat = StreamFormat.MpegTs,
    val groupQualities: Boolean = true,
    val guideDownload: GuideDownload = GuideDownload.Automatic,
    /** Goes on to a show's next episode after a short countdown, as most streaming apps do. */
    val autoplayNext: Boolean = true,
)

/** Trades channel-change speed against tolerance of unstable streams. */
public enum class Buffering { Fast, Balanced, Stable }

/** Guides are large, so someone may want to say when. */
public enum class GuideDownload { Automatic, WhenAsked }

public enum class StreamFormat { MpegTs, Hls }
