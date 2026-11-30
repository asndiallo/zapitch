package app.zapitch.domain.model

public data class PlaybackSettings(
    val buffering: Buffering = Buffering.Fast,
    val format: StreamFormat = StreamFormat.MpegTs,
    val groupQualities: Boolean = true,
    val guideDownload: GuideDownload = GuideDownload.Automatic,
)

/** Trades channel-change speed against tolerance of unstable streams. */
public enum class Buffering { Fast, Balanced, Stable }

/** Guides are large, so someone may want to say when. */
public enum class GuideDownload { Automatic, WhenAsked }

public enum class StreamFormat { MpegTs, Hls }
