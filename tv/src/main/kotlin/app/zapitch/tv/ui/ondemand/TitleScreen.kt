package app.zapitch.tv.ui.ondemand

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKind
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.ondemand.PlayTarget
import app.zapitch.presentation.ondemand.TitleUiState
import app.zapitch.tv.R
import app.zapitch.tv.player.ondemand.ProgressLine
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.MainAction
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.component.PlaceholderButton
import app.zapitch.tv.ui.component.PlaceholderLines
import app.zapitch.tv.ui.component.RemoveAction
import app.zapitch.tv.ui.component.ScreenFocus
import app.zapitch.tv.ui.component.Segments
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.shell.LocalFocusMemory
import app.zapitch.tv.ui.shell.rememberFocus
import app.zapitch.tv.ui.theme.screenEdge
import app.zapitch.tv.ui.theme.screenTop
import coil3.compose.AsyncImage

private const val POSTER_RATIO = 2f / 3f
private const val PLOT_LINES = 4

// The text keeps to the left, over the darkest part of the backdrop.
private val textWidth = 560.dp
private val gap = 20.dp
private val focusRoom = 8.dp

@Composable
fun TitleScreen(
    state: TitleUiState,
    onPlay: (episode: Episode?, fromBeginning: Boolean) -> Unit,
    onToggleMyList: () -> Unit,
    onForget: () -> Unit,
    onSeason: (Int) -> Unit,
    onRetry: () -> Unit,
    onTitle: (Title) -> Unit,
) {
    // Coming back from a similar title or from playing, focus returns to where it was.
    ScreenFocus(ready = state.target != null || state.loading is Operation.Failed) { first ->
        TitlePage(state, first, onPlay, onToggleMyList, onForget, onSeason, onRetry, onTitle)
    }
}

@Composable
private fun TitlePage(
    state: TitleUiState,
    first: FocusRequester,
    onPlay: (episode: Episode?, fromBeginning: Boolean) -> Unit,
    onToggleMyList: () -> Unit,
    onForget: () -> Unit,
    onSeason: (Int) -> Unit,
    onRetry: () -> Unit,
    onTitle: (Title) -> Unit,
) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val title = state.title ?: return@Box
        val backdrop =
            rememberBackdrop(state.details?.backdropUrl, state.details != null || state.loading is Operation.Failed)
        TitleBackdrop(backdrop)
        var section by remember { mutableStateOf(Section.About) }
        var aboutHeight by remember { mutableIntStateOf(0) }
        var episodesHeight by remember { mutableIntStateOf(0) }
        var cut by remember { mutableStateOf(false) }
        var reading by remember { mutableStateOf(false) }
        val gapPx = with(LocalDensity.current) { gap.roundToPx() }
        val hasEpisodes =
            state.details
                ?.seasons
                .orEmpty()
                .isNotEmpty()
        // One place per part, so nothing moves the page but going from one part to the next. The name stays.
        val target =
            when (section) {
                Section.About -> 0
                Section.Episodes -> aboutHeight
                Section.Similar -> aboutHeight + if (hasEpisodes) episodesHeight else 0
            }
        val shift by animateIntAsState(target, label = "shift")
        // Margins inside the moving part, so focused buttons and cards, which grow, aren't cut at its edges.
        Column(Modifier.fillMaxSize().padding(top = screenTop), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                title.name,
                Modifier.padding(horizontal = screenEdge).width(textWidth),
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.displayMedium,
            )
            Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(Alignment.Top, unbounded = true)
                        .offset { IntOffset(0, -shift) }
                        .padding(start = screenEdge, end = screenEdge, top = focusRoom, bottom = screenTop),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .onSizeChanged { aboutHeight = it.height + gapPx }
                            .onFocusChanged { if (it.hasFocus) section = Section.About },
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.width(textWidth), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SoftText(facts(title, state.details))
                            if (state.details == null && state.loading == Operation.Running) {
                                PlaceholderLines(stringResource(R.string.loading_titles), lines = 3)
                            }
                            Plot(state.details) { cut = cut || it }
                            Actions(state, first, onPlay, onToggleMyList, onForget, onRetry, { reading = true }, cut)
                            if (state.loading != Operation.Running) {
                                OperationMessage(state.loading, running = stringResource(R.string.loading_titles))
                            }
                            Credits(state.details) { cut = cut || it }
                        }
                        if (backdrop.state == Backdrop.Missing) Poster(title.posterUrl)
                    }
                    if (hasEpisodes) {
                        Column(
                            Modifier
                                .onSizeChanged { episodesHeight = it.height + gapPx }
                                .onFocusChanged { if (it.hasFocus) section = Section.Episodes },
                            verticalArrangement = Arrangement.spacedBy(gap),
                        ) { Episodes(state, onSeason, onPlay) }
                    }
                    Box(Modifier.onFocusChanged { if (it.hasFocus) section = Section.Similar }) {
                        TitleRow(stringResource(R.string.more_like_this), "similar", state.similar, onTitle)
                    }
                }
            }
        }
        val details = state.details
        if (reading && details != null) AboutTitle(title.name, details, onClose = { reading = false })
    }
}

/** The parts of the page, each brought up under the name when focus goes there. */
private enum class Section { About, Episodes, Similar }

@Composable
private fun Poster(url: String?) {
    AsyncImage(
        url,
        contentDescription = null,
        modifier =
            Modifier
                .width(210.dp)
                .aspectRatio(POSTER_RATIO)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        contentScale = ContentScale.Crop,
    )
}

/** [onCut] says whether the plot was too long to show whole. */
@Composable
private fun Plot(
    details: TitleDetails?,
    onCut: (Boolean) -> Unit,
) {
    details?.plot?.let {
        Text(
            it,
            maxLines = PLOT_LINES,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge,
            onTextLayout = { layout -> onCut(layout.hasVisualOverflow) },
        )
    }
}

/** Who made it and who's in it, each on one line, as cast lists run long. */
@Composable
private fun Credits(
    details: TitleDetails?,
    onCut: (Boolean) -> Unit,
) {
    details?.director?.let { Credit(stringResource(R.string.directed_by, it), onCut) }
    details?.cast?.let { Credit(stringResource(R.string.starring, it), onCut) }
}

@Composable
private fun Credit(
    text: String,
    onCut: (Boolean) -> Unit,
) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyMedium,
        onTextLayout = { onCut(it.hasVisualOverflow) },
    )
}

@Composable
private fun Actions(
    state: TitleUiState,
    first: FocusRequester,
    onPlay: (Episode?, Boolean) -> Unit,
    onToggleMyList: () -> Unit,
    onForget: () -> Unit,
    onRetry: () -> Unit,
    onAbout: () -> Unit,
    cut: Boolean,
) {
    val target = state.target
    val memory = LocalFocusMemory.current
    // The main button appears once it's known what it plays, and takes focus unless coming back puts it elsewhere.
    LaunchedEffect(target != null, state.loading, state.inHistory) { if (!memory.restoring) first.requestFocus() }
    Row(Modifier.focusRestorer(first).focusGroup(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (target != null) {
            MainAction(
                icon = R.drawable.ic_play,
                text = playText(target),
                label = playLabel(target),
                onClick = { onPlay(target.episode, false) },
                modifier = Modifier.focusRequester(first).rememberFocus("play"),
            )
            if (target.resumes != null) {
                IconAction(
                    R.drawable.ic_restart,
                    stringResource(R.string.start_over),
                    { onPlay(target.episode, true) },
                    Modifier.rememberFocus("restart"),
                )
            }
        } else if (state.loading is Operation.Failed) {
            IconAction(
                R.drawable.ic_retry,
                stringResource(R.string.try_again),
                onRetry,
                Modifier.focusRequester(first),
            )
        } else if (state.loading == Operation.Running) {
            PlaceholderButton()
        }
        IconAction(
            if (state.inMyList) R.drawable.ic_check else R.drawable.ic_add,
            stringResource(if (state.inMyList) R.string.in_my_list else R.string.add_to_list),
            onToggleMyList,
            Modifier.rememberFocus("mylist"),
        )
        // Only when the page couldn't show it all; removing stays last, out of the way.
        if (cut) IconAction(R.drawable.ic_info, stringResource(R.string.more_info), onAbout)
        if (state.inHistory) RemoveAction(stringResource(R.string.remove_from_history), onForget)
    }
    // How far into a movie; an episode shows its own on its card.
    target?.resumes?.takeIf { target.episode == null }?.let {
        ProgressLine(it.fraction, Modifier.width(resumeWidth), color = MaterialTheme.colorScheme.primary)
    }
}

private val resumeWidth = 220.dp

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
    LazyRow(
        Modifier.fillMaxWidth().focusRestorer(),
        // Room for a focused card, which grows.
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        items(state.episodes, key = { it.episode.id }) { item ->
            EpisodeCard(
                item.episode,
                item.progress,
                onClick = { onPlay(item.episode, false) },
                modifier = Modifier.rememberFocus("episode/${item.episode.id}"),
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
