package app.zapitch.presentation.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.CategoryGroup
import app.zapitch.domain.port.GroupSelection
import app.zapitch.domain.port.SourceStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

public data class GroupSection(
    val sourceName: String,
    val groups: List<CategoryGroup>,
)

public class GroupsViewModel(
    private val selection: GroupSelection,
    sources: SourceStore,
) : ViewModel() {
    public val sections: StateFlow<List<GroupSection>> =
        combine(selection.groups(), sources.sources()) { groups, all ->
            val names = all.associate { it.id to it.name }
            groups.groupBy { it.source }.map { (source, own) -> GroupSection(names[source].orEmpty(), own) }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    public fun toggle(group: CategoryGroup) {
        viewModelScope.launch { selection.setSelected(group, !group.selected) }
    }

    public fun showAll() {
        viewModelScope.launch { selection.clearSelection() }
    }
}
