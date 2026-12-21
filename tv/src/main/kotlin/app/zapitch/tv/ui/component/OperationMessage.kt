package app.zapitch.tv.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.UiError
import app.zapitch.tv.R

@Composable
fun OperationMessage(
    operation: Operation,
    running: String,
    modifier: Modifier = Modifier,
    done: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    when (operation) {
        Operation.Idle -> Unit
        Operation.Running -> Text(running, modifier, color = scheme.onSurfaceVariant)
        Operation.Done -> done?.let { Text(it, modifier, color = scheme.onSurfaceVariant) }
        is Operation.Failed -> Text(stringResource(operation.error.message), modifier, color = scheme.error)
    }
}

internal val UiError.message: Int
    get() =
        when (this) {
            UiError.InvalidAddress -> R.string.error_address
            UiError.InvalidLogin -> R.string.error_login
            UiError.InactiveAccount -> R.string.error_inactive
            UiError.Unreachable -> R.string.error_unreachable
            UiError.UnexpectedResponse -> R.string.error_response
            UiError.WebPage -> R.string.error_web_page
            UiError.Unknown -> R.string.error_unknown
        }
