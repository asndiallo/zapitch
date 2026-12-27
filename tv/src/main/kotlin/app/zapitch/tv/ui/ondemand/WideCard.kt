package app.zapitch.tv.ui.ondemand

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.tv.player.ondemand.ProgressLine
import app.zapitch.tv.ui.component.PictureSurface
import coil3.compose.AsyncImage

private const val WIDE_RATIO = 16f / 9f

/** A title as a wide picture, or its whole poster until its wide picture is known. */
@Composable
internal fun WideCard(
    name: String,
    pictureUrl: String?,
    posterUrl: String?,
    detail: String,
    progress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val picture = pictureUrl ?: posterUrl
    // A poster is too narrow to cover the name, which only stands in for a picture that is missing or still loading.
    var shown by remember(picture) { mutableStateOf(false) }
    Column(Modifier.width(184.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PictureSurface(onClick, modifier.fillMaxWidth().aspectRatio(WIDE_RATIO)) {
            Text(
                name,
                Modifier.align(Alignment.Center).padding(10.dp).alpha(if (shown) 0f else 1f),
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
            )
            AsyncImage(
                picture,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = if (pictureUrl == null) ContentScale.Fit else ContentScale.Crop,
                onSuccess = { shown = true },
            )
            ProgressLine(
                progress,
                Modifier.align(Alignment.BottomStart).padding(8.dp),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                name,
                Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
