package app.zapitch.presentation.copy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.minutes

/** Offers what [gather] gives to one device, only between [start] and [stop] and for a limited time. */
public class CopyToDeviceViewModel(
    private val host: CopyHost,
    private val gather: suspend () -> String,
) : ViewModel() {
    private val _state = MutableStateFlow<CopyState>(CopyState.Off)
    public val state: StateFlow<CopyState> = _state.asStateFlow()
    private var job: Job? = null
    private var confirmation = CompletableDeferred<Unit>()

    public fun start() {
        job?.cancel()
        _state.value = CopyState.Starting
        val confirmed = CompletableDeferred<Unit>().also { confirmation = it }
        job =
            viewModelScope.launch {
                _state.value =
                    try {
                        withTimeout(LIFETIME) { host.send(gather, { onStep(it, confirmed) }, confirmed::await) }
                        CopyState.Sent
                    } catch (_: TimeoutCancellationException) {
                        CopyState.Expired
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: CopyUnavailableException) {
                        CopyState.Unavailable
                    } catch (_: CopyFailedException) {
                        CopyState.Failed
                    }
            }
    }

    /** The same code is on both screens. */
    public fun confirm() {
        if (_state.value !is CopyState.Matching) return
        _state.value = CopyState.Sending
        confirmation.complete(Unit)
    }

    public fun stop() {
        job?.cancel()
        job = null
        _state.value = CopyState.Off
    }

    /** On the main thread, so one from before [stop] can't come after it. */
    private fun onStep(
        step: CopyStep,
        from: CompletableDeferred<Unit>,
    ) {
        viewModelScope.launch {
            if (job?.isActive != true || confirmation !== from) return@launch
            _state.value =
                when (step) {
                    is CopyStep.Ready -> CopyState.Waiting(step.address)
                    is CopyStep.Found -> CopyState.Matching(step.code)
                }
        }
    }

    private companion object {
        val LIFETIME = 5.minutes
    }
}
