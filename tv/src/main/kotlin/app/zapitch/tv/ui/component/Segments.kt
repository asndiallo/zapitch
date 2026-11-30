package app.zapitch.tv.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.zapitch.tv.ui.shell.rememberFocus

/** A choice between a few views of the same screen. [id] keeps different choices apart. */
@Composable
fun <T> Segments(
    id: String,
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    // Full width, so moving up or down always finds the row, wherever the user is.
    fillWidth: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val width = if (fillWidth) Modifier.fillMaxWidth() else Modifier
    LazyRow(width.focusRestorer(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(options, key = { it.toString() }) { option ->
            val isSelected = option == selected
            Surface(
                onClick = { onSelect(option) },
                modifier = Modifier.rememberFocus("$id/$option").semantics { this.selected = isSelected },
                shape = ClickableSurfaceDefaults.shape(CircleShape),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                colors =
                    ClickableSurfaceDefaults.colors(
                        containerColor = if (isSelected) scheme.secondaryContainer else Color.Transparent,
                        contentColor = if (isSelected) scheme.onSurface else scheme.onSurfaceVariant,
                        focusedContainerColor = scheme.inverseSurface,
                        focusedContentColor = scheme.inverseOnSurface,
                    ),
            ) {
                Text(
                    label(option),
                    Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    maxLines = 1,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}
