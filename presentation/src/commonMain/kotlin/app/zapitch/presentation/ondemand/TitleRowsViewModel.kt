package app.zapitch.presentation.ondemand

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Suggestion
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategory
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.TitleReader
import app.zapitch.domain.usecase.GetTitleDetails
import app.zapitch.domain.usecase.LoadTitles
import app.zapitch.domain.usecase.SuggestTitles
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.runOperation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The first titles of a category. */
public data class TitleRow(
    val category: TitleCategory,
    val titles: List<Title>,
    /** The category has more than these. */
    val hasMore: Boolean,
)

public data class TitleRowsUiState(
    val groups: List<String> = emptyList(),
    val group: String? = null,
    /** What the provider added lately in this group, newest first, of what's downloaded so far. */
    val newest: List<Title> = emptyList(),
    /** Because of what was watched lately in this group. */
    val suggestions: List<Suggestion> = emptyList(),
    val rows: List<TitleRow> = emptyList(),
    /** More rows follow as someone moves down. */
    val hasMore: Boolean = false,
    val loading: Operation = Operation.Running,
) {
    val isEmpty: Boolean get() = newest.isEmpty() && suggestions.isEmpty() && rows.isEmpty()
}

/**
 * Rows to find something in: what's new, what's like the last ones watched, then the provider's first categories, in its order. A category loads as
 * someone comes near its row, and a row stays as it is once shown, so nothing moves under them.
 */
public class TitleRowsViewModel(
    private val kind: TitleKind,
    private val sources: Set<SourceId>,
    private val reader: TitleReader,
    private val loadTitles: LoadTitles,
    getDetails: GetTitleDetails,
    private val clock: Clock,
    private val suggest: SuggestTitles,
) : ViewModel() {
    private data class Place(
        val groups: List<String>,
        val group: String?,
        val categories: List<TitleCategory>,
    )

    private val chosen = MutableStateFlow<String?>(null)

    /** How many category rows someone has come to. */
    private val reached = MutableStateFlow(0)
    private val visit = MutableStateFlow(0)
    private var startedAt = 0L

    private val shown = MutableStateFlow(TitleRowsUiState())
    public val state: StateFlow<TitleRowsUiState> = shown.asStateFlow()

    private val looks = TitleLooks(reader, getDetails, viewModelScope)
    public val look: StateFlow<TitleLook?> = looks.look

    init {
        viewModelScope.launch { visit.collectLatest { browse() } }
    }

    /** Someone came here. Rows that are a day old, or failed, are made again. */
    public fun open() {
        val old = startedAt != 0L && clock.epochMillis() - startedAt > MAX_AGE_MILLIS
        if (old || shown.value.loading is Operation.Failed) visit.update { it + 1 }
    }

    public fun openGroup(group: String) {
        chosen.value = group
    }

    /** The row at [index] of [TitleRowsUiState.rows] has focus. */
    public fun reach(index: Int): Unit = reached.update { maxOf(it, index + 1) }

    /** [key] is null for what isn't a title. */
    public fun look(key: TitleKey?): Unit = looks.look(key)

    private suspend fun browse(): Unit =
        coroutineScope {
            startedAt = clock.epochMillis()
            shown.update { TitleRowsUiState(it.groups, it.group) }
            val listing = MutableStateFlow<Operation>(Operation.Running)
            patiently { runOperation({ listing.value = it }) { loadTitles.categories(sources, kind) } }
            combine(reader.categories(kind), chosen, ::placeOf).distinctUntilChanged().collectLatest { place ->
                if (place.group == null) {
                    listing.collect { shown.value = TitleRowsUiState(loading = it) }
                } else {
                    fill(place, place.group)
                }
            }
        }

    private fun placeOf(
        all: List<TitleCategory>,
        chosen: String?,
    ): Place {
        val groups = all.map { it.group }.distinct()
        val group = chosen?.takeIf { it in groups } ?: groups.firstOrNull()
        return Place(groups, group, all.filter { it.group == group }.take(MAX_ROWS))
    }

    private suspend fun fill(
        place: Place,
        group: String,
    ): Unit =
        coroutineScope {
            reached.value = 0
            shown.value = TitleRowsUiState(place.groups, group)
            // Above the other rows, so they're settled before any of them shows.
            var newest: List<Title>? = null
            val suggestions = async { suggest.fromHistory(kind, group) }
            // With little downloaded so far, what's new is mostly what the first categories bring, so it waits for them.
            val sparse = reader.newestIn(kind, group, MAX_TITLES).size < MAX_TITLES
            val rows = ArrayList<TitleRow>()
            for ((index, category) in place.categories.withIndex()) {
                reached.first { rows.size <= it + ROWS_AHEAD }
                var loading: Operation = Operation.Running
                val load = patiently { runOperation({ loading = it }) { loadTitles.category(category.key) } }
                var titles = reader.first(category.key, MAX_TITLES + 1)
                if (titles.isEmpty()) {
                    load.join()
                    titles = reader.first(category.key, MAX_TITLES + 1)
                }
                if (titles.isNotEmpty()) {
                    rows += TitleRow(category, titles.take(MAX_TITLES), hasMore = titles.size > MAX_TITLES)
                }
                val last = index == place.categories.lastIndex
                val failed = loading.takeIf { it is Operation.Failed && titles.isEmpty() }
                if (newest == null && (!sparse || index >= ROWS_AHEAD || last || failed != null)) {
                    newest = reader.newestIn(kind, group, MAX_TITLES)
                }
                newest?.let {
                    shown.value =
                        TitleRowsUiState(
                            groups = place.groups,
                            group = group,
                            newest = it,
                            suggestions = suggestions.await(),
                            rows = rows.toList(),
                            hasMore = !last && failed == null,
                            loading = failed ?: Operation.Done,
                        )
                }
                // The others would fail too, each after a wait of its own.
                if (failed != null) return@coroutineScope
                load.join()
            }
        }

    /** Starts [work] and waits for it a moment. What's stored shows if it takes longer, and it still ends. */
    private suspend fun CoroutineScope.patiently(work: suspend () -> Unit) =
        launch { work() }.also { withTimeoutOrNull(PATIENCE_MILLIS) { it.join() } }

    private companion object {
        const val MAX_AGE_MILLIS = 24L * 60 * 60 * 1000
        const val PATIENCE_MILLIS = 2_000L
        const val MAX_TITLES = 20

        // Every row is drawn, each with its posters. All categories has the rest.
        const val MAX_ROWS = 12

        // One in view under the row in focus, and one more so moving down never waits.
        const val ROWS_AHEAD = 2
    }
}
