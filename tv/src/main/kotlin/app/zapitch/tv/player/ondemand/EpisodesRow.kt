package app.zapitch.tv.player.ondemand

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.Season
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.Segments
import app.zapitch.tv.ui.ondemand.episodeCode
import app.zapitch.tv.ui.ondemand.episodeDetail
import app.zapitch.tv.ui.theme.screenEdge

private val fade =
    Brush.verticalGradient(
        0f to Color.Transparent,
        0.3f to Color.Black.copy(alpha = 0.8f),
        1f to Color.Black.copy(alpha = 0.92f),
    )

/** The show's episodes along the bottom of the player, opening on the one playing. */
@Composable
internal fun EpisodesRow(
    seasons: List<Season>,
    playing: Episode,
    progress: Map<Long?, Progress>,
    onChoose: (Episode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var season by remember { mutableIntStateOf(playing.season) }
    val episodes = seasons.firstOrNull { it.number == season }?.episodes.orEmpty()
    val current = remember { FocusRequester() }
    Column(
        modifier
            .fillMaxWidth()
            .background(fade)
            // Only top and bottom, so cards can scroll off the sides of the screen instead of being cut.
            .padding(top = 96.dp, bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.episodes),
            Modifier.padding(horizontal = screenEdge),
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall,
        )
        if (seasons.size > 1) {
            Box(Modifier.padding(horizontal = screenEdge)) {
                Segments(
                    "player-season",
                    seasons.map { it.number },
                    season,
                    label = { stringResource(R.string.season, it) },
                    onSelect = { season = it },
                )
            }
        }
        // Keyed by season, so each one opens at its start, and the playing one at the episode playing.
        val list = key(season) { rememberLazyListState(episodes.indexOfFirst { it.id == playing.id }.coerceAtLeast(0)) }
        LazyRow(
            Modifier.focusRestorer(),
            state = list,
            // Room for a focused card to grow.
            contentPadding = PaddingValues(horizontal = screenEdge, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(episodes, key = { it.id }) { episode ->
                val isPlaying = episode.id == playing.id
                EpisodeCard(
                    episode = episode,
                    progress = progress[episode.id],
                    playing = isPlaying,
                    onClick = { onChoose(episode) },
                    modifier = if (isPlaying) Modifier.focusRequester(current) else Modifier,
                )
            }
        }
    }
    LaunchedEffect(Unit) {
        // The cards are there from the next frame on.
        withFrameNanos {}
        current.requestFocus()
    }
}

@Composable
private fun EpisodeCard(
    episode: Episode,
    progress: Progress?,
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier.width(300.dp).height(136.dp).onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = scheme.surfaceVariant.copy(alpha = 0.9f),
                contentColor = scheme.onSurface,
                focusedContainerColor = scheme.inverseSurface,
                focusedContentColor = scheme.inverseOnSurface,
            ),
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(episodeCode(episode.season, episode.number), style = MaterialTheme.typography.labelLarge)
                if (playing) {
                    // Lime marks it, except on a focused card, where it couldn't be read on white.
                    Text(
                        stringResource(R.string.now_playing),
                        color = if (focused) scheme.inverseOnSurface else scheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            Text(
                episode.name.ifEmpty { episodeCode(episode.season, episode.number) },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
            val started = progress?.takeIf { it.started && !it.finished && it.durationMillis > 0 }
            if (started != null) {
                ProgressLine(started.positionMillis.toFloat() / started.durationMillis, color = scheme.primary)
            } else {
                episodeDetail(episode, progress)?.let {
                    Text(it, maxLines = 1, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
