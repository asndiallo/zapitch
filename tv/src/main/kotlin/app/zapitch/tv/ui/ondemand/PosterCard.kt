package app.zapitch.tv.ui.ondemand

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.zapitch.tv.player.ondemand.ProgressLine
import coil3.compose.AsyncImage

private const val POSTER_RATIO = 2f / 3f

/** A poster with its name below. The name also stands in for a poster that's missing or still loading. */
@Composable
internal fun PosterCard(
    name: String,
    posterUrl: String?,
    detail: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().aspectRatio(POSTER_RATIO),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
            border =
                ClickableSurfaceDefaults.border(
                    focusedBorder =
                        Border(BorderStroke(3.dp, scheme.inverseSurface), shape = RoundedCornerShape(8.dp)),
                ),
            colors =
                ClickableSurfaceDefaults.colors(
                    containerColor = scheme.surfaceVariant,
                    contentColor = scheme.onSurface,
                    focusedContainerColor = scheme.surfaceVariant,
                    focusedContentColor = scheme.onSurface,
                ),
        ) {
            Box(Modifier.fillMaxSize()) {
                Text(
                    name,
                    Modifier.align(Alignment.Center).padding(10.dp),
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                )
                AsyncImage(
                    posterUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).padding(8.dp)) }
            }
        }
        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
        Text(
            detail,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
