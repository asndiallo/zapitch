package app.zapitch.presentation.ondemand

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.Season
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.TitleReader
import app.zapitch.domain.port.WatchStore
import app.zapitch.domain.usecase.FindSimilarTitles
import app.zapitch.domain.usecase.GetTitleDetails
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.runOperation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

public data class EpisodeItem(
    val episode: Episode,
    val progress: Progress?,
)

/** What the main button plays. */
public data class PlayTarget(
    /** Null for a movie. */
    val episode: Episode?,
    val resumes: Progress?,
)

public data class TitleUiState(
    val title: Title? = null,
    val details: TitleDetails? = null,
    val loading: Operation = Operation.Running,
    val target: PlayTarget? = null,
    val inMyList: Boolean = false,
    val inHistory: Boolean = false,
    val season: Int? = null,
    val episodes: List<EpisodeItem> = emptyList(),
    /** Others sharing its genre, or else its category. */
    val similar: List<Title> = emptyList(),
)

/** One movie or show: what it's about, where to go on, and its episodes. */
public class TitleViewModel(
    private val key: TitleKey,
    private val reader: TitleReader,
    private val getDetails: GetTitleDetails,
    private val findSimilar: FindSimilarTitles,
    private val watch: WatchStore,
    private val clock: Clock,
) : ViewModel() {
    private val title = MutableStateFlow<Title?>(null)
    private val details = MutableStateFlow<TitleDetails?>(null)
    private val loading = MutableStateFlow<Operation>(Operation.Running)
    private val chosenSeason = MutableStateFlow<Int?>(null)
    private val similar = MutableStateFlow(emptyList<Title>())

    private val content =
        combine(title, details, loading, chosenSeason, similar) { title, details, loading, season, similar ->
            TitleUiState(title, details, loading, season = season, similar = similar)
        }

    public val state: StateFlow<TitleUiState> =
        combine(content, watch.progressOf(key), watch.myList()) { content, progress, list ->
            withProgress(content, progress).copy(
                inMyList = list.any { it.key == key },
                inHistory = progress.isNotEmpty(),
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, TitleUiState())

    init {
        load()
    }

    public fun load() {
        viewModelScope.launch {
            title.value = reader.find(key)
            runOperation({ loading.value = it }) { details.value = getDetails(key) }
            // After the details, which give a movie its genre. Without them, the category still has some.
            launch { similar.value = findSimilar(key) }
            // Without a word, since the page already shows what was known.
            getDetails.update(key)?.let { details.value = it }
        }
    }

    public fun openSeason(number: Int) {
        chosenSeason.value = number
    }

    public fun toggleMyList() {
        val current = title.value ?: return
        viewModelScope.launch {
            val kept = watch.myList().first().any { it.key == key }
            watch.setInMyList(current, !kept, clock.epochMillis())
        }
    }

    public fun removeFromHistory() {
        viewModelScope.launch { watch.forget(key) }
    }

    private fun withProgress(
        state: TitleUiState,
        progress: Map<Long?, Progress>,
    ): TitleUiState {
        if (key.kind == TitleKind.Movie) return state.copy(target = PlayTarget(null, progress[null]?.resumable()))
        val seasons = state.details?.seasons.orEmpty()
        val target = NextUp.of(seasons, progress)
        val season = state.season ?: target?.season ?: seasons.firstOrNull()?.number
        return state.copy(
            target = target?.let { PlayTarget(it, progress[it.id]?.resumable()) },
            season = season,
            episodes = episodesOf(seasons, season).map { EpisodeItem(it, progress[it.id]) },
        )
    }

    private fun episodesOf(
        seasons: List<Season>,
        number: Int?,
    ): List<Episode> = seasons.firstOrNull { it.number == number }?.episodes.orEmpty()

    private fun Progress.resumable(): Progress? = takeIf { it.started && !it.finished }
}
