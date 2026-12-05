package app.zapitch.tv.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged

/** A small button whose name, given to [onHint], shows beside its row while it has focus. */
@Composable
internal fun HintedAction(
    icon: Int,
    label: String,
    onClick: () -> Unit,
    onHint: (String?) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focused, label) { onHint(label.takeIf { focused }) }
    DisposableEffect(Unit) { onDispose { onHint(null) } }
    IconAction(
        icon = icon,
        label = label,
        onClick = onClick,
        modifier = Modifier.onFocusChanged { focused = it.isFocused },
        small = true,
    )
}
