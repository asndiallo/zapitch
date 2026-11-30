package app.zapitch.presentation.catchup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.Station
import app.zapitch.domain.usecase.CatchUp
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.runOperation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The quality whose recordings to show: the one being watched if it has any. */
public fun Station.recorded(playing: Channel? = null): Channel? =
    playing?.takeIf { it.archiveDays > 0 } ?: variants.firstOrNull { it.archiveDays > 0 }

public data class CatchUpUiState(
    val programmes: List<Programme> = emptyList(),
    val loading: Operation = Operation.Running,
)

/** What a channel showed before. */
public class CatchUpViewModel(
    private val channel: Channel,
    private val catchUp: CatchUp,
) : ViewModel() {
    private val _state = MutableStateFlow(CatchUpUiState())
    public val state: StateFlow<CatchUpUiState> = _state.asStateFlow()

    init {
        load()
    }

    public fun load() {
        viewModelScope.launch {
            runOperation({ step -> _state.update { it.copy(loading = step) } }) {
                val found = catchUp.recordings(channel)
                _state.update { it.copy(programmes = found) }
            }
        }
    }
}
