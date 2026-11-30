package app.zapitch.tv.ui.ondemand

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKind
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.ondemand.EpisodeItem
import app.zapitch.presentation.ondemand.PlayTarget
import app.zapitch.presentation.ondemand.TitleUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.MainAction
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.component.RemoveAction
import app.zapitch.tv.ui.component.Segments
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.shell.rememberFocus
import app.zapitch.tv.ui.theme.ScreenFrame
import coil3.compose.AsyncImage

private const val POSTER_RATIO = 2f / 3f
private const val SECONDS_PER_MINUTE = 60

@Composable
fun TitleScreen(
    state: TitleUiState,
    onPlay: (episode: Episode?, fromBeginning: Boolean) -> Unit,
    onToggleMyList: () -> Unit,
    onForget: () -> Unit,
    onSeason: (Int) -> Unit,
    onRetry: () -> Unit,
) {
    ScreenFrame {
        val title = state.title ?: return@ScreenFrame
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            AsyncImage(
                title.posterUrl,
                contentDescription = null,
                modifier =
                    Modifier
                        .width(
                            210.dp,
                        ).aspectRatio(
                            POSTER_RATIO,
                        ).clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Crop,
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    title.name,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.headlineMedium,
                )
                SoftText(facts(title, state.details))
                Plot(state.details, short = title.key.kind == TitleKind.Show)
                Actions(state, onPlay, onToggleMyList, onForget, onRetry)
                OperationMessage(state.loading, running = stringResource(R.string.loading_titles))
                Episodes(state, onSeason, onPlay)
            }
        }
    }
}

@Composable
private fun Plot(
    details: TitleDetails?,
    short: Boolean,
) {
    details?.plot?.let {
        Text(
            it,
            maxLines = if (short) 2 else 6,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
    if (!short) details?.cast?.let { SoftText(it) }
}

@Composable
private fun Actions(
    state: TitleUiState,
    onPlay: (Episode?, Boolean) -> Unit,
    onToggleMyList: () -> Unit,
    onForget: () -> Unit,
    onRetry: () -> Unit,
) {
    val first = remember { FocusRequester() }
    val target = state.target
    // The main button appears once it's known what it plays.
    LaunchedEffect(target != null, state.loading, state.inHistory) { first.requestFocus() }
    Row(Modifier.focusRestorer(first).focusGroup(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (target != null) {
            MainAction(
                icon = R.drawable.ic_play,
                text = playText(target),
                label = playLabel(target),
                onClick = { onPlay(target.episode, false) },
                modifier = Modifier.focusRequester(first),
            )
            if (target.resumes != null) {
                IconAction(
                    R.drawable.ic_restart,
                    stringResource(R.string.start_over),
                    { onPlay(target.episode, true) },
                )
            }
        } else if (state.loading is Operation.Failed) {
            IconAction(
                R.drawable.ic_retry,
                stringResource(R.string.try_again),
                onRetry,
                Modifier.focusRequester(first),
            )
        }
        IconAction(
            if (state.inMyList) R.drawable.ic_check else R.drawable.ic_add,
            stringResource(if (state.inMyList) R.string.in_my_list else R.string.add_to_list),
            onToggleMyList,
        )
        if (state.inHistory) RemoveAction(stringResource(R.string.remove_from_history), onForget)
    }
}

/** What will play, next to a play icon that says the rest. */
@Composable
private fun playText(target: PlayTarget): String =
    target.episode?.let { episodeCode(it.season, it.number) }
        ?: target.resumes?.let { clock(it) }
        ?: stringResource(R.string.play)

@Composable
private fun Episodes(
    state: TitleUiState,
    onSeason: (Int) -> Unit,
    onPlay: (Episode?, Boolean) -> Unit,
) {
    val seasons =
        state.details
            ?.seasons
            .orEmpty()
            .map { it.number }
    if (seasons.isEmpty()) return
    if (seasons.size > 1) {
        Segments("season", seasons, state.season, label = { stringResource(R.string.season, it) }, onSelect = onSeason)
    }
    LazyColumn(
        Modifier.fillMaxSize().focusRestorer(),
        contentPadding = PaddingValues(bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(state.episodes, key = { it.episode.id }) { item ->
            TvRow(
                title = episodeTitle(item.episode),
                onClick = { onPlay(item.episode, false) },
                modifier = Modifier.rememberFocus("episode/${item.episode.id}"),
                detail = episodeDetail(item),
            )
        }
    }
}

@Composable
private fun playLabel(target: PlayTarget): String {
    val code = target.episode?.let { episodeCode(it.season, it.number) }
    val resumes = target.resumes
    return when {
        code == null && resumes == null -> stringResource(R.string.play)
        code == null -> stringResource(R.string.resume_at, clock(resumes))
        resumes == null -> stringResource(R.string.play_episode, code)
        else -> stringResource(R.string.resume_episode, code)
    }
}

@Composable
private fun episodeDetail(item: EpisodeItem): String? {
    val progress = item.progress
    return when {
        progress?.finished == true -> {
            stringResource(R.string.watched)
        }

        progress?.started == true -> {
            stringResource(R.string.resume_at, clock(progress))
        }

        else -> {
            item.episode.durationSeconds
                ?.takeIf { it >= SECONDS_PER_MINUTE }
                ?.let { minutes(it) }
        }
    }
}

@Composable
private fun facts(
    title: Title,
    details: TitleDetails?,
): String =
    listOfNotNull(
        title.year?.toString(),
        title.rating?.let { stringResource(R.string.rating, it) },
        details?.durationSeconds?.let { minutes(it) },
        title.quality.ifEmpty { null },
        details?.genre,
    ).joinToString("  ·  ")

@Composable
private fun minutes(seconds: Int): String =
    stringResource(
        R.string.minutes,
        (seconds + SECONDS_PER_MINUTE / 2) / SECONDS_PER_MINUTE,
    )

private fun clock(progress: Progress?): String =
    DateUtils.formatElapsedTime((progress?.positionMillis ?: 0) / DateUtils.SECOND_IN_MILLIS)
