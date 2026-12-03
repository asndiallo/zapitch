package app.zapitch.tv.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.zapitch.presentation.sleep.SleepState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.ActionCard
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.clockTime

/** The sleep timer, as every player shows it. */
data class Sleep(
    val state: SleepState = SleepState(),
    /** Moves to the next choice, given when what's playing ends, if that's known. */
    val onNext: (playingEndsAtMillis: Long?) -> Unit = {},
)

/** One button: each press sets the next time, and its name says when playback stops. */
@Composable
internal fun SleepAction(
    sleep: Sleep,
    playingEndsAtMillis: () -> Long?,
) {
    val endsAt = sleep.state.endsAtMillis
    IconAction(
        R.drawable.ic_bedtime,
        if (endsAt ==
            null
        ) {
            stringResource(R.string.sleep_timer)
        } else {
            stringResource(R.string.sleep_stops_at, clockTime(endsAt))
        },
        { sleep.onNext(playingEndsAtMillis()) },
    )
}

/** The last minute's warning, over whatever is on screen. Back keeps watching too. */
@Composable
fun SleepWarning(onKeepWatching: () -> Unit) =
    ActionCard(
        title = stringResource(R.string.sleep_ending),
        detail = stringResource(R.string.sleep_ending_detail),
        onDismiss = onKeepWatching,
    ) { first ->
        IconAction(R.drawable.ic_play, stringResource(R.string.keep_watching), onKeepWatching, first)
    }
