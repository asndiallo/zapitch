package app.zapitch.tv.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface

/** A picture that can be chosen, such as a poster. Focus is a ring around it, since filling it would hide it. */
@Composable
internal fun PictureSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        border =
            ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(3.dp, scheme.inverseSurface), shape = shape),
            ),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = scheme.surfaceVariant,
                contentColor = scheme.onSurface,
                focusedContainerColor = scheme.surfaceVariant,
                focusedContentColor = scheme.onSurface,
            ),
        content = content,
    )
}
