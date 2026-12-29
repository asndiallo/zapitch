package app.zapitch.presentation.ondemand

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.catalog.WordMatch
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.TitleReader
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

    private fun titles(query: Query): Flow<List<Title>> =
        if (category == null || query.scope == TitleSearchScope.All) {
            reader.search(query.text, setOf(kind))
        } else {
            val match = WordMatch(query.text)
            reader.titles(category).map { titles -> titles.filter { it.name in match } }
        }

    private companion object {
        const val KEEP_MILLIS = 5_000L
    }
}
