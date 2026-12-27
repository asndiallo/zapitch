package app.zapitch.tv.ui.ondemand

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.Progress
import app.zapitch.tv.player.ondemand.ProgressLine
import app.zapitch.tv.ui.component.PictureSurface
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest

private const val STILL_RATIO = 16f / 9f

// Twice the card's width in dp covers a 1080p screen; providers' stills are rarely larger.
private const val STILL_WIDTH = 480
private const val STILL_HEIGHT = 270
private val cardWidth = 240.dp

/** An episode as a still with its name below. Its number stands in for a still that's missing or still loading. */
@Composable
internal fun EpisodeCard(
    episode: Episode,
    progress: Progress?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.width(cardWidth), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PictureSurface(onClick, modifier.aspectRatio(STILL_RATIO)) {
            Text(
                episodeCode(episode.season, episode.number),
                Modifier.align(Alignment.Center),
                style = MaterialTheme.typography.titleMedium,
            )
            episode.imageUrl?.let {
                AsyncImage(
                    ImageRequest
                        .Builder(LocalPlatformContext.current)
                        .data(it)
                        .size(STILL_WIDTH, STILL_HEIGHT)
                        .build(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            progress?.takeIf { it.started }?.let {
                ProgressLine(
                    if (it.finished) 1f else it.fraction,
                    Modifier.align(Alignment.BottomStart).padding(8.dp),
                    color = scheme.primary,
                )
            }
        }
        Text(
            episodeTitle(episode),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelLarge,
        )
        episodeDetail(episode, progress)?.let {
            Text(it, color = scheme.onSurfaceVariant, maxLines = 1, style = MaterialTheme.typography.bodySmall)
        }
    }
}
