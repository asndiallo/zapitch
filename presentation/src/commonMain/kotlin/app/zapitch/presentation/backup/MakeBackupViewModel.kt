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
        /** The names of the sources that aren't in it, since their logins couldn't be read. */
        val leftOut: List<String> = emptyList(),
    ) : MakeBackupState

    public data object Expired : MakeBackupState

    public data object Unavailable : MakeBackupState

    public data object Failed : MakeBackupState
}

/**
 * Offers a backup of what [gather] gives to a phone, only between [start] and [pause] and for a limited time.
 *
 * There's one file and one code for as long as this lives: the code may be on paper already when the screen goes off
 * or the network is lost, and a new one wouldn't open the file that was saved with the first.
 */
public class MakeBackupViewModel(
    private val host: BackupHost,
    private val gather: suspend () -> BackupContent,
) : ViewModel() {
    private class Made(
        val backup: SealedBackup,
        val leftOut: List<String>,
    )

    private val _state = MutableStateFlow<MakeBackupState>(MakeBackupState.Off)
    public val state: StateFlow<MakeBackupState> = _state.asStateFlow()
    private var made: Made? = null
    private var job: Job? = null

    public fun start() {
        job?.cancel()
        show(MakeBackupState.Starting)
        job =
            viewModelScope.launch {
                try {
                    val made = made ?: make().also { made = it }
                    withTimeoutOrNull(LIFETIME) {
                        host.offer(made.backup, onReady = { onReady(made, it) }, onTaken = ::onTaken)
                    }
                    show(MakeBackupState.Expired)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: BackupUnavailableException) {
                    show(MakeBackupState.Unavailable)
                } catch (_: Exception) {
                    show(MakeBackupState.Failed)
                }
            }
    }

    /** Nothing can be fetched any more. What's shown stays, until [start]. */
    public fun pause() {
        job?.cancel()
        job = null
    }

    private suspend fun make(): Made {
        val content = gather()
        return Made(host.seal(content.text), content.leftOut)
    }

    /** The code stays in sight once there's a file it opens, whatever happens next. */
    private fun show(next: MakeBackupState): Unit =
        _state.update { if (it is MakeBackupState.Ready && it.taken) it else next }

    private fun onReady(
        made: Made,
        address: String,
    ): Unit =
        _state.update {
            MakeBackupState.Ready(
                BackupOffer(address, made.backup.code),
                taken = it is MakeBackupState.Ready && it.taken,
                leftOut = made.leftOut,
            )
        }

    private fun onTaken(): Unit = _state.update { if (it is MakeBackupState.Ready) it.copy(taken = true) else it }

    private companion object {
        val LIFETIME = 10.minutes
    }
}
