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

/** One row in More: each press sets the next time, and it says when playback stops. */
@Composable
internal fun sleepEntry(
    sleep: Sleep,
    playingEndsAtMillis: () -> Long?,
): MoreEntry.Action {
    val endsAt = sleep.state.endsAtMillis
    return MoreEntry.Action(
        R.drawable.ic_bedtime,
        stringResource(R.string.sleep_timer),
        { sleep.onNext(playingEndsAtMillis()) },
        value = endsAt?.let { stringResource(R.string.sleep_stops_at, clockTime(it)) } ?: stringResource(R.string.off),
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
