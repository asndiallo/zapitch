package app.zapitch.presentation.catchup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.usecase.CatchUp
import app.zapitch.presentation.common.toUiError
import app.zapitch.presentation.ondemand.WatchUiState
import app.zapitch.presentation.player.StreamRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Plays a recording. Its place isn't kept, because the provider soon deletes it. */
public class RecordingViewModel(
    private val channel: Channel,
    private val programme: Programme,
    private val catchUp: CatchUp,
) : ViewModel() {
    private var requests = 0
    private var position = 0L
    private var locating: Job? = null

    private val _state = MutableStateFlow(WatchUiState(name = programme.title))
    public val state: StateFlow<WatchUiState> = _state.asStateFlow()

    init {
        reload()
    }

    public fun onProgress(positionMillis: Long) {
        position = positionMillis
    }

    public fun onEnded(): Unit = _state.update { it.copy(finished = true) }

    /** Goes on where playback was. */
    public fun reload() {
        locating?.cancel()
        locating =
            viewModelScope.launch {
                try {
                    val location = catchUp.locate(channel, programme)
                    _state.update {
                        it.copy(stream = StreamRequest(++requests, location), startAtMillis = position, error = null)
                    }
                } catch (e: ProviderException) {
                    _state.update { it.copy(error = e.toUiError()) }
                }
            }
    }
}
