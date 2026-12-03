package app.zapitch.tv.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

private val buttonSize = 52.dp
private val smallButtonSize = 44.dp
private val iconSize = 28.dp

/** A round button. Only the focused one shows its name, so a row of them stays calm. A [small] one's name is shown elsewhere. */
@Composable
internal fun IconAction(
    icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    warning: Boolean = false,
) {
    if (small) {
        RoundAction(icon, label, onClick, modifier, smallButtonSize, warning)
        return
    }
    var focused by remember { mutableStateOf(false) }
    Column(
        // Names may be wider than their button.
        Modifier.size(width = buttonSize, height = buttonSize + 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        RoundAction(icon, label, onClick, modifier.onFocusChanged { focused = it.isFocused }, buttonSize, warning)
        Text(
            label,
            Modifier
                .wrapContentWidth(unbounded = true)
                .alpha(if (focused) 1f else 0f)
                .clearAndSetSemantics {},
            maxLines = 1,
            softWrap = false,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun RoundAction(
    icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    size: Dp,
    warning: Boolean,
) = ActionSurface(label, onClick, modifier.size(size), warning) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) { ActionIcon(icon) }
}

/** A round button with [text] instead of an icon, such as a digit. */
@Composable
internal fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = ActionSurface(text, onClick, modifier.size(buttonSize)) {
    Box(Modifier.size(buttonSize), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleLarge)
    }
}

/** The main thing to do, with [text] beside its icon. [label] says it in full. */
@Composable
internal fun MainAction(
    icon: Int,
    text: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ActionSurface(label, onClick, modifier) {
        Row(
            Modifier.padding(start = 16.dp, end = 24.dp, top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActionIcon(icon)
            Text(text, maxLines = 1, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun ActionSurface(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    warning: Boolean = false,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = label },
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = scheme.onSurface.copy(alpha = 0.16f),
                contentColor = scheme.onSurface,
                focusedContainerColor = if (warning) scheme.error else scheme.inverseSurface,
                focusedContentColor = scheme.inverseOnSurface,
            ),
    ) { content() }
}

@Composable
private fun ActionIcon(icon: Int) = Icon(painterResource(icon), contentDescription = null, Modifier.size(iconSize))
