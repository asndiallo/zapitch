package app.zapitch.tv.ui.update

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.zapitch.presentation.update.UpdateState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.ActionCard
import app.zapitch.tv.ui.component.IconAction

/** Offers a new release on Home. Back or Later puts it away until the next day's check. */
@Composable
fun UpdateCard(
    state: UpdateState,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
) {
    val release = state.release ?: return
    ActionCard(
        title = stringResource(R.string.update_out, release.version.toString()),
        detail = state.step.text() ?: release.summary,
        onDismiss = onLater,
    ) { first ->
        // The same buttons throughout, so focus never loses its place. Update does nothing while one is under way.
        IconAction(R.drawable.ic_download, stringResource(R.string.update), onUpdate, first)
        IconAction(R.drawable.ic_close, stringResource(R.string.later), onLater)
    }
}
