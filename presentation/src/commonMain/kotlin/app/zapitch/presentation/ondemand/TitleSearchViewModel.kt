package app.zapitch.presentation.ondemand

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.catalog.WordMatch
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.port.TitleReader
import app.zapitch.presentation.common.Operation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlin.time.Duration.Companion.milliseconds

public enum class TitleSearchScope { Category, All }

public data class TitleSearchUiState(
    val text: String = "",
    val scope: TitleSearchScope = TitleSearchScope.Category,
    val titles: List<Title> = emptyList(),
    /** False while only opened categories can be searched. */
    val hasEverything: Boolean = true,
    val download: Operation = Operation.Idle,
    val searched: Boolean = false,
) {
    val foundNothing: Boolean get() = searched && text.isNotBlank() && titles.isEmpty()
}

/** Finds movies, or shows, in one category or in all of them. */
public class TitleSearchViewModel(
    private val category: TitleCategoryKey,
    private val sources: Set<SourceId>,
    private val reader: TitleReader,
    private val downloads: TitleDownloads,
) : ViewModel() {
    private data class Query(
        val text: String = "",
        val scope: TitleSearchScope = TitleSearchScope.Category,
    )

    private val query = MutableStateFlow(Query())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val found: Flow<TitleSearchUiState> =
        query.transformLatest { current ->
            if (current.text.isBlank()) {
                emit(TitleSearchUiState(current.text, current.scope))
            } else {
                delay(TYPING_PAUSE)
                emitAll(
                    titles(current).map { TitleSearchUiState(current.text, current.scope, it, searched = true) },
                )
            }
        }

    public val state: StateFlow<TitleSearchUiState> =
        combine(
            found,
            reader.isComplete(category.kind),
            downloads.of(sources, category.kind),
        ) { found, complete, download -> found.copy(hasEverything = complete, download = download) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), TitleSearchUiState())

    public fun search(text: String): Unit = query.update { it.copy(text = text) }

    public fun searchIn(scope: TitleSearchScope): Unit = query.update { it.copy(scope = scope) }

    /** Also brings a list that's already there up to date. */
    public fun download(): Unit = downloads.start(sources, category.kind)

    private fun titles(query: Query): Flow<List<Title>> =
        when (query.scope) {
            TitleSearchScope.All -> {
                reader.search(query.text, setOf(category.kind))
            }

            TitleSearchScope.Category -> {
                val match = WordMatch(query.text)
                reader.titles(category).map { titles -> titles.filter { it.name in match } }
            }
        }

    private companion object {
        val TYPING_PAUSE = 250.milliseconds
        const val KEEP_MILLIS = 5_000L
    }
}
