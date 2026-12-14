package app.zapitch.tv.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.presentation.sync.PairState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.shell.rememberFocus

/** How far pairing with another device is, and the one or two things to do about it. */
@Composable
internal fun PairSteps(
    state: PairState,
    onStart: () -> Unit,
    onConfirm: () -> Unit,
    onStop: () -> Unit,
    /** For the row that starts or stops it. */
    modifier: Modifier = Modifier,
) {
    Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Explanation(state)
    }
    if (state is PairState.Matching) {
        // Above the row that has focus, so a press meant for that one never shares a login.
        TvRow(stringResource(R.string.pair_match), onConfirm, Modifier.rememberFocus("pair-match"))
    }
    TvRow(
        title =
            stringResource(
                when {
                    state is PairState.Matching -> R.string.pair_differ
                    state.isOpen -> R.string.pair_stop
                    else -> R.string.pair_start
                },
            ),
        onClick = if (state.isOpen) onStop else onStart,
        modifier = modifier,
    )
}

/** While another device can still pair with this one. */
internal val PairState.isOpen: Boolean
    get() =
        when (this) {
            PairState.Starting, is PairState.Waiting, is PairState.Matching, PairState.Finishing -> true
            PairState.Off, is PairState.Paired, PairState.Expired, PairState.Unavailable, PairState.Failed -> false
        }

@Composable
private fun Explanation(state: PairState) {
    when (state) {
        PairState.Off, PairState.Starting -> {
            SoftText(stringResource(R.string.pair_explanation))
        }

        is PairState.Waiting -> {
            SoftText(stringResource(R.string.pair_waiting))
            SoftText(stringResource(R.string.pair_address, state.address))
        }

        is PairState.Matching -> {
            Text(
                "${state.code.take(3)} ${state.code.drop(3)}",
                style = MaterialTheme.typography.displayMedium.copy(letterSpacing = 4.sp),
            )
            SoftText(stringResource(R.string.pair_compare))
        }

        PairState.Finishing -> {
            SoftText(stringResource(R.string.pair_finishing))
        }

        is PairState.Paired -> {
            SoftText(stringResource(R.string.pair_done, state.name))
        }

        PairState.Expired -> {
            SoftText(stringResource(R.string.pair_expired))
        }

        PairState.Unavailable -> {
            SoftText(stringResource(R.string.no_local_network))
        }

        PairState.Failed -> {
            SoftText(stringResource(R.string.pair_failed))
        }
    }
}
