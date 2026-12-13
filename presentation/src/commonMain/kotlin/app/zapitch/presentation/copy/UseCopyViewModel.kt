package app.zapitch.presentation.copy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.DeviceCopy
import app.zapitch.domain.usecase.UseCopy
import app.zapitch.presentation.common.UiError
import app.zapitch.presentation.common.toUiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

public sealed interface UseCopyState {
    public data object Idle : UseCopyState

    public data object Running : UseCopyState

    /** [unloaded] are the sources whose channels couldn't be loaded. */
    public data class Done(
        val unloaded: List<String>,
    ) : UseCopyState

    /** There's nothing in it, or it's from a version this one doesn't understand. */
    public data object Unusable : UseCopyState

    public data class Failed(
        val error: UiError,
    ) : UseCopyState
}

/** Replaces this device's profiles with those of the text another sent, which [read] understands. */
public class UseCopyViewModel(
    private val useCopy: UseCopy,
    private val read: (String) -> DeviceCopy?,
) : ViewModel() {
    private val _state = MutableStateFlow<UseCopyState>(UseCopyState.Idle)
    public val state: StateFlow<UseCopyState> = _state.asStateFlow()

    public fun use(text: String) {
        if (_state.value == UseCopyState.Running) return
        val copy = read(text)
        if (copy == null || copy.sources.isEmpty() || copy.profiles.isEmpty()) {
            _state.value = UseCopyState.Unusable
            return
        }
        _state.value = UseCopyState.Running
        viewModelScope.launch {
            _state.value =
                try {
                    UseCopyState.Done(useCopy(copy))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    UseCopyState.Failed(e.toUiError())
                }
        }
    }
}
