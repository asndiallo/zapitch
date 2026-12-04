package app.zapitch.presentation.player

import app.zapitch.domain.model.Buffering
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.LivePause
import app.zapitch.domain.model.Station
import app.zapitch.domain.model.StreamLocation
import app.zapitch.presentation.common.UiError
import app.zapitch.presentation.guide.NowNext

public data class PlayerUiState(
    val station: Station? = null,
    /** The quality being played. */
    val channel: Channel? = null,
    val favorite: Boolean = false,
    val guide: NowNext = NowNext(),
    val stream: StreamRequest? = null,
    val error: UiError? = null,
    val buffering: Buffering = Buffering.Fast,
    val livePause: LivePause = LivePause.Off,
    /** The channel watched before this one, which one press goes back to. */
    val last: Station? = null,
    /** Its number among the favorites, if it's one. */
    val number: Int? = null,
    /** How many favorites there are, which is the highest number. */
    val favoriteCount: Int = 0,
)

/** One start of a stream. [number] makes a restart of the same location a new request. */
public data class StreamRequest(
    val number: Int,
    val location: StreamLocation,
)
