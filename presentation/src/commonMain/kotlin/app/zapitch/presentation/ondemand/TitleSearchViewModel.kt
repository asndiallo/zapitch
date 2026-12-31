package app.zapitch.presentation.ondemand

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.TitleReader
import app.zapitch.domain.usecase.FindByTopic
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.searchAsTyped
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

public enum class TitleSearchScope { Category, All }

public data class TitleSearchUiState(
    val text: String = "",
    val scope: TitleSearchScope = TitleSearchScope.Category,
    val titles: List<Title> = emptyList(),
    /** False while only opened categories can be searched. */
    val hasEverything: Boolean = true,
    val download: Operation = Operation.Idle,
    val searched: Boolean = false,
    /** New words, or a new place to look, are being looked for, so nothing found for them is shown yet. */
    val searching: Boolean = false,
) {
    val foundNothing: Boolean get() = searched && text.isNotBlank() && titles.isEmpty()
}

/** Finds movies, or shows, in one category or in all of them. */
public class TitleSearchViewModel(
    private val kind: TitleKind,
    /** Null to look in all of them only. */
    private val category: TitleCategoryKey?,
    private val sources: Set<SourceId>,
    private val reader: TitleReader,
    private val findByTopic: FindByTopic,
    private val downloads: TitleDownloads,
) : ViewModel() {
    private data class Query(
        val text: String = "",
        val scope: TitleSearchScope,
    )

    private val firstScope = if (category == null) TitleSearchScope.All else TitleSearchScope.Category

    private val query = MutableStateFlow(Query(scope = firstScope))

    private val found: Flow<TitleSearchUiState> =
        query.searchAsTyped(
            isBlank = { it.text.isBlank() },
            empty = { TitleSearchUiState(it.text, it.scope) },
            searching = { TitleSearchUiState(it.text, it.scope, searching = true) },
        ) { current ->
            titles(current).map { TitleSearchUiState(current.text, current.scope, it, searched = true) }
        }

    public val state: StateFlow<TitleSearchUiState> =
        combine(
            found,
            reader.isComplete(kind),
            downloads.of(sources, kind),
        ) { found, complete, download -> found.copy(hasEverything = complete, download = download) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(KEEP_MILLIS),
                TitleSearchUiState(scope = firstScope),
            )

    public fun search(text: String): Unit = query.update { it.copy(text = text) }

    public fun searchIn(scope: TitleSearchScope): Unit = query.update { it.copy(scope = scope) }

    /** Also brings a list that's already there up to date. */
    public fun download(): Unit = downloads.start(sources, kind)

    private fun titles(query: Query): Flow<List<Title>> {
        val within = category.takeIf { query.scope == TitleSearchScope.Category }
        val named = if (within == null) reader.search(query.text, setOf(kind)) else reader.search(query.text, within)
        return combine(named, findByTopic(query.text, setOf(kind), within), ::together)
    }

    /** A few by name come first, as a genre can be the start of one, then those of the genre, then the other names. */
    private fun together(
        named: List<Title>,
        byTopic: List<Title>,
    ): List<Title> = (named.take(NAMES_FIRST) + byTopic + named.drop(NAMES_FIRST)).distinctBy { it.key }

    private companion object {
        const val KEEP_MILLIS = 5_000L

        /** Two rows on a TV. */
        const val NAMES_FIRST = 14
    }
}
