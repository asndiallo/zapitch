package app.zapitch.presentation.sync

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

/** Lets one device pair with this one, only between [start] and [stop] and for a limited time. */
public class PairViewModel(
    private val host: PairHost,
) : ViewModel() {
    private val _state = MutableStateFlow<PairState>(PairState.Off)
    public val state: StateFlow<PairState> = _state.asStateFlow()
    private var job: Job? = null
    private var confirmation = CompletableDeferred<Unit>()

    public fun start() {
        job?.cancel()
        _state.value = PairState.Starting
        val confirmed = CompletableDeferred<Unit>().also { confirmation = it }
        job =
            viewModelScope.launch {
                _state.value =
                    try {
                        val device = withTimeout(LIFETIME) { host.pair({ onStep(it, confirmed) }, confirmed::await) }
                        PairState.Paired(device.name)
                    } catch (_: TimeoutCancellationException) {
                        PairState.Expired
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: PairUnavailableException) {
                        PairState.Unavailable
                    } catch (_: PairFailedException) {
                        PairState.Failed
                    }
            }
    }

    /** The same code is on both screens. */
    public fun confirm() {
        if (_state.value !is PairState.Matching) return
        _state.value = PairState.Finishing
        confirmation.complete(Unit)
    }

    public fun stop() {
        job?.cancel()
        job = null
        _state.value = PairState.Off
    }

    /** On the main thread, so one from before [stop] can't come after it. */
    private fun onStep(
        step: PairStep,
        from: CompletableDeferred<Unit>,
    ) {
        viewModelScope.launch {
            if (job?.isActive != true || confirmation !== from) return@launch
            _state.value =
                when (step) {
                    is PairStep.Ready -> PairState.Waiting(step.address)
                    is PairStep.Found -> PairState.Matching(step.code)
                }
        }
    }

    private companion object {
        val LIFETIME = 5.minutes
    }
}
