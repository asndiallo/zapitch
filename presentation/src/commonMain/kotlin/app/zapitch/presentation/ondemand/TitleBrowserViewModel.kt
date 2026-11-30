package app.zapitch.presentation.ondemand

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategory
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.TitleReader
import app.zapitch.domain.usecase.LoadTitles
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.runOperation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

public data class TitleBrowserUiState(
    val groups: List<String> = emptyList(),
    val group: String? = null,
    val categories: List<TitleCategory> = emptyList(),
    val category: TitleCategoryKey? = null,
    val titles: List<Title> = emptyList(),
    val loading: Operation = Operation.Running,
)

/** Language, then category, then posters. A category's titles load when it's opened. */
public class TitleBrowserViewModel(
    private val kind: TitleKind,
    private val sources: Set<SourceId>,
    reader: TitleReader,
    private val loadTitles: LoadTitles,
) : ViewModel() {
    private data class Choice(
        val group: String? = null,
        val category: TitleCategoryKey? = null,
    )

    private data class Place(
        val groups: List<String>,
        val group: String?,
        val categories: List<TitleCategory>,
        val category: TitleCategoryKey?,
    )

    private val choice = MutableStateFlow(Choice())
    private val loading = MutableStateFlow<Operation>(Operation.Running)
    private val place: Flow<Place> = combine(reader.categories(kind), choice, ::placeOf).distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val titles: Flow<Pair<TitleCategoryKey?, List<Title>>> =
        place.map { it.category }.distinctUntilChanged().flatMapLatest { category ->
            if (category == null) flowOf(null to emptyList()) else reader.titles(category).map { category to it }
        }

    public val state: StateFlow<TitleBrowserUiState> =
        combine(place, titles, loading, ::uiState)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), TitleBrowserUiState())

    init {
        viewModelScope.launch {
            runOperation({ loading.value = it }) { loadTitles.categories(sources, kind) }
            // Only the category being looked at, and never two at once.
            place.map { it.category }.distinctUntilChanged().collectLatest { category ->
                if (category != null) runOperation({ loading.value = it }) { loadTitles.category(category) }
            }
        }
    }

    public fun openGroup(group: String): Unit = choice.update { Choice(group = group) }

    public fun openCategory(category: TitleCategory): Unit = choice.update { Choice(category.group, category.key) }

    private fun placeOf(
        all: List<TitleCategory>,
        choice: Choice,
    ): Place {
        val groups = all.map { it.group }.distinct()
        val group = choice.group?.takeIf { it in groups } ?: groups.firstOrNull()
        val categories = all.filter { it.group == group }
        val category = categories.firstOrNull { it.key == choice.category } ?: categories.firstOrNull()
        return Place(groups, group, categories, category?.key)
    }

    private fun uiState(
        place: Place,
        titles: Pair<TitleCategoryKey?, List<Title>>,
        loading: Operation,
    ) = TitleBrowserUiState(
        groups = place.groups,
        group = place.group,
        categories = place.categories,
        category = place.category,
        titles = if (titles.first == place.category) titles.second else emptyList(),
        loading = loading,
    )

    private companion object {
        const val KEEP_MILLIS = 5_000L
    }
}
