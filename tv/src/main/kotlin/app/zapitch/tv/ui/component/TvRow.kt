package app.zapitch.tv.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

@Composable
fun TvRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    detail: String? = null,
    supporting: String? = null,
    /** An icon that says something about the row. */
    mark: Int? = null,
    onLongClick: (() -> Unit)? = null,
    leading: (@Composable BoxScope.() -> Unit)? = null,
) {
    ListItem(
        selected = selected,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        // Rows stay put, so text doesn't shift while moving through a list.
        scale = ListItemDefaults.scale(focusedScale = 1f, focusedSelectedScale = 1f),
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent =
            supporting?.let {
                { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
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
private fun Trailing(
    detail: String?,
    mark: Int?,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        mark?.let { Icon(painterResource(it), contentDescription = null, Modifier.size(20.dp)) }
        detail?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
    }
}
