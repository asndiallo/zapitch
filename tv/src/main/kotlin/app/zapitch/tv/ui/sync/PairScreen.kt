package app.zapitch.tv.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.presentation.sync.PairState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.StartFocus
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.theme.ScreenFrame

/** On a new TV, whose profiles then come from the other device. */
@Composable
fun PairScreen(
    state: PairState,
    onStart: () -> Unit,
    onConfirm: () -> Unit,
    onLeave: () -> Unit,
) {
    val first = remember { FocusRequester() }
    ScreenFrame {
        Column(Modifier.width(520.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.pair_start), style = MaterialTheme.typography.headlineMedium)
            if (state is PairState.Paired) {
                // The profiles open by themselves. With none on the other device, there's signing in.
                SoftText(stringResource(R.string.pair_done_new, state.name), Modifier.padding(bottom = 14.dp))
                TvRow(stringResource(R.string.done), onLeave, Modifier.focusRequester(first))
                StartFocus(first)
            } else {
                PairSteps(state, onStart, onConfirm, onLeave, Modifier.focusRequester(first))
                StartFocus(first)
            }
        }
    }
}
