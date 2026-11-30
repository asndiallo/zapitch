package app.zapitch.tv.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import app.zapitch.tv.R

/**
 * Removes on the second press. Leaving it in between calls it off. With [onHint], the button is small and its name is
 * shown wherever the hint goes; null means there's nothing to show.
 */
@Composable
internal fun RemoveAction(
    label: String,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    onHint: ((String?) -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    var armed by remember { mutableStateOf(false) }
    val name = if (armed) stringResource(R.string.press_again) else label
    val hint by rememberUpdatedState(onHint)
    LaunchedEffect(focused, name) { hint?.invoke(name.takeIf { focused }) }
    IconAction(
        icon = R.drawable.ic_delete,
        label = name,
        onClick = {
            if (armed) onRemove()
            armed = !armed
        },
        modifier =
            modifier.onFocusChanged {
                focused = it.isFocused
                if (!it.isFocused) armed = false
            },
        small = onHint != null,
        warning = armed,
    )
}
