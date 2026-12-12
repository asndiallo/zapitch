package app.zapitch.domain.model

public data class PlaybackSettings(
    val buffering: Buffering = Buffering.Fast,
    /** Keeping live TV as it plays lets it be paused, at the cost of writing to the TV's storage all the time. */
    val livePause: LivePause = LivePause.Always,
    val format: StreamFormat = StreamFormat.MpegTs,
    val groupQualities: Boolean = true,
    val guideDownload: GuideDownload = GuideDownload.Automatic,
    /** Goes on to a show's next episode after a short countdown, as most streaming apps do. */
    val autoplayNext: Boolean = true,
    val picture: PictureFit = PictureFit.Whole,
    /** Switches the TV to a refresh rate that suits the video. Off by default: the screen goes dark while it switches. */
    val matchFrameRate: Boolean = false,
)

/**
 * How a picture whose shape isn't the screen's fills it: whole with bars, cropped to fill, or stretched. The last two
 * show it at that shape whatever the stream says, as some channels are sent with the wrong one.
 */
public enum class PictureFit { Whole, Fill, Stretch, SixteenNine, FourThree }

/** Trades channel-change speed against tolerance of unstable streams. */
public enum class Buffering { Fast, Balanced, Stable }

/**
 * When live TV is kept so it can be paused: always while watching, only once paused, which writes far less, or never.
 */
public enum class LivePause { Always, WhenPaused, Off }

/** Guides are large, so someone may want to say when. */
public enum class GuideDownload { Automatic, WhenAsked }

public enum class StreamFormat { MpegTs, Hls }
