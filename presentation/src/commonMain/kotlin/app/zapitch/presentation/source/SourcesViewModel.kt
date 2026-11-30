package app.zapitch.presentation.source

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.Source
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.SourceStore
import app.zapitch.domain.usecase.RefreshSource
import app.zapitch.domain.usecase.RemoveSource
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.runOperation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

public data class SourcesUiState(
    val sources: List<Source> = emptyList(),
    val operation: Operation = Operation.Idle,
    val removeRequested: SourceId? = null,
)

public class SourcesViewModel(
    sources: SourceStore,
    private val refreshSource: RefreshSource,
    private val removeSource: RemoveSource,
) : ViewModel() {
    private val operation = MutableStateFlow<Operation>(Operation.Idle)
    private val removeRequested = MutableStateFlow<SourceId?>(null)

    public val state: StateFlow<SourcesUiState> =
        combine(sources.sources(), operation, removeRequested, ::SourcesUiState)
            .stateIn(viewModelScope, SharingStarted.Eagerly, SourcesUiState())

    public fun refresh(source: SourceId) {
        removeRequested.value = null
        run { refreshSource(source) }
    }

    /** Removing erases the login and favorites, so it takes a second press. */
    public fun requestRemove(source: SourceId) {
        if (operation.value == Operation.Running) return
        if (removeRequested.value != source) {
            removeRequested.value = source
            return
        }
        removeRequested.value = null
        viewModelScope.launch { removeSource(source) }
    }

    /** One at a time: a refresh must not refill a source that is being removed. */
    private fun run(block: suspend () -> Unit) {
        if (operation.value == Operation.Running) return
        operation.value = Operation.Running
        viewModelScope.launch { runOperation({ operation.value = it }, block) }
    }
}
