package app.zapitch.presentation.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.minutes

public sealed interface MakeBackupState {
    public data object Off : MakeBackupState

    public data object Starting : MakeBackupState

    /** Once [taken], a phone has the file, and the person still needs the code. */
    public data class Ready(
        val offer: BackupOffer,
        val taken: Boolean = false,
    ) : MakeBackupState

    public data object Expired : MakeBackupState

    public data object Unavailable : MakeBackupState

    public data object Failed : MakeBackupState
}

/** Offers a backup of what [gather] gives to a phone, only between [start] and [stop] and for a limited time. */
public class MakeBackupViewModel(
    private val host: BackupHost,
    private val gather: suspend () -> String,
) : ViewModel() {
    private val _state = MutableStateFlow<MakeBackupState>(MakeBackupState.Off)
    public val state: StateFlow<MakeBackupState> = _state.asStateFlow()
    private var job: Job? = null

    public fun start() {
        job?.cancel()
        _state.value = MakeBackupState.Starting
        job =
            viewModelScope.launch {
                try {
                    withTimeoutOrNull(LIFETIME) { host.offer(gather, ::onReady, ::onTaken) }
                    // The code stays in sight when there's a file it opens.
                    _state.update { if (it is MakeBackupState.Ready && it.taken) it else MakeBackupState.Expired }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: BackupUnavailableException) {
                    _state.value = MakeBackupState.Unavailable
                } catch (_: Exception) {
                    _state.value = MakeBackupState.Failed
                }
            }
    }

    public fun stop() {
        job?.cancel()
        job = null
        _state.value = MakeBackupState.Off
    }

    /** Only what a running [start] waits for, so nothing late shows a code again. */
    private fun onReady(offer: BackupOffer): Unit =
        _state.update { if (it == MakeBackupState.Starting) MakeBackupState.Ready(offer) else it }

    private fun onTaken(): Unit = _state.update { if (it is MakeBackupState.Ready) it.copy(taken = true) else it }

    private companion object {
        val LIFETIME = 10.minutes
    }
}
