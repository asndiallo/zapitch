package app.zapitch.tv.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.tv.player.ondemand.ProgressLine

@Composable
fun TvRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    detail: String? = null,
    supporting: String? = null,
    /** How far through [supporting] is, for something that's on. */
    progress: Float? = null,
    /** An icon that says something about the row. */
    mark: Int? = null,
    onLongClick: (() -> Unit)? = null,
    leading: (@Composable BoxScope.() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    ListItem(
        selected = selected,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.onFocusChanged { focused = it.isFocused },
        // Rows stay put, so text doesn't shift while moving through a list.
        scale = ListItemDefaults.scale(focusedScale = 1f, focusedSelectedScale = 1f),
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent =
            supporting?.let {
                { Supporting(it, progress, focused) }
            },
        leadingContent = leading,
        trailingContent =
            if (detail != null || mark != null) {
                { Trailing(detail, mark) }
            } else {
                null
            },
    )
}

@Composable
private fun Supporting(
    text: String,
    progress: Float?,
    focused: Boolean,
) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(text, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
    progress?.let {
        // The accent would vanish on a focused row.
        val color = if (focused) LocalContentColor.current else MaterialTheme.colorScheme.primary
        ProgressLine(it, Modifier.width(56.dp), color = color)
    }
}

@Composable
private fun Trailing(
    detail: String?,
    mark: Int?,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        mark?.let { Icon(painterResource(it), contentDescription = null, Modifier.size(20.dp)) }
        detail?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
    }
}
