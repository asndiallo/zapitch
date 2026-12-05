package app.zapitch.tv.ui.ondemand

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.zapitch.domain.model.TitleDetails
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.ActionCard
import app.zapitch.tv.ui.component.IconAction

/** The whole plot and credits, which the page cuts short to keep its buttons and episodes in view. */
@Composable
internal fun AboutTitle(
    name: String,
    details: TitleDetails,
    onClose: () -> Unit,
) {
    val text =
        listOfNotNull(
            details.plot,
            details.director?.let { stringResource(R.string.directed_by, it) },
            details.cast?.let { stringResource(R.string.starring, it) },
        ).joinToString("\n\n")
    ActionCard(title = name, detail = text, onDismiss = onClose) { first ->
        IconAction(R.drawable.ic_close, stringResource(R.string.close), onClose, first)
    }
}
