package app.zapitch.presentation.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.minutes

/** Listens only between [start] and [stop], for one submission and a limited time. */
public class PairingViewModel(
    private val host: PairingHost,
) : ViewModel() {
    private val _state = MutableStateFlow<PairingState>(PairingState.Off)
    public val state: StateFlow<PairingState> = _state.asStateFlow()
    private var job: Job? = null

    public fun start(onSubmission: (SignInSubmission) -> Unit) {
        job?.cancel()
        _state.value = PairingState.Off
        job =
            viewModelScope.launch {
                try {
                    val submission =
                        withTimeout(LIFETIME) { host.receive { _state.value = PairingState.Ready(it) } }
                    _state.value = PairingState.Received
                    onSubmission(submission)
                } catch (_: TimeoutCancellationException) {
                    _state.value = PairingState.Expired
                } catch (e: CancellationException) {
                    throw e
                } catch (_: PairingUnavailableException) {
                    _state.value = PairingState.Unavailable
                }
            }
    }

    public fun stop() {
        job?.cancel()
        job = null
        _state.value = PairingState.Off
    }

    private companion object {
        val LIFETIME = 5.minutes
    }
}
