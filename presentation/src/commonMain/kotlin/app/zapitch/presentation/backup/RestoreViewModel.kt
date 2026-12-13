package app.zapitch.presentation.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.DeviceCopy
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.usecase.RestoreProfiles
import app.zapitch.presentation.common.UiError
import app.zapitch.presentation.common.toUiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A profile in a backup. */
public data class BackedUpProfile(
    val name: String,
    val color: ProfileColor,
    val kids: Boolean,
    /** It's on this device too, and what it has there would be lost. */
    val replaces: Boolean,
    val chosen: Boolean,
)

public sealed interface RestoreState {
    public data object Idle : RestoreState

    public data object Reading : RestoreState

    /** There's nothing in it, or it's from a version this one doesn't understand. */
    public data object Unusable : RestoreState

    /** With [confirming], the next [RestoreViewModel.restore] replaces what's here. */
    public data class Choosing(
        val profiles: List<BackedUpProfile>,
        val confirming: Boolean = false,
    ) : RestoreState {
        public val canRestore: Boolean get() = profiles.any { it.chosen }
        public val replaces: Boolean get() = profiles.any { it.chosen && it.replaces }
    }

    public data object Running : RestoreState

    /** [unloaded] are the sources whose channels couldn't be loaded. */
    public data class Done(
        val unloaded: List<String>,
    ) : RestoreState

    public data class Failed(
        val error: UiError,
    ) : RestoreState
}

/** Puts back the profiles the person chooses from the text of a backup, which [read] understands. */
public class RestoreViewModel(
    private val restoreProfiles: RestoreProfiles,
    private val read: suspend (String) -> DeviceCopy?,
) : ViewModel() {
    private val _state = MutableStateFlow<RestoreState>(RestoreState.Idle)
    public val state: StateFlow<RestoreState> = _state.asStateFlow()
    private var backup: DeviceCopy? = null

    public fun open(text: String) {
        if (_state.value == RestoreState.Running || _state.value == RestoreState.Reading) return
        _state.value = RestoreState.Reading
        viewModelScope.launch {
            val read = read(text)?.takeIf { it.profiles.isNotEmpty() }
            backup = read
            _state.value =
                if (read == null) RestoreState.Unusable else RestoreState.Choosing(read.profiles.offered())
        }
    }

    public fun toggle(index: Int) {
        val choosing = _state.value as? RestoreState.Choosing ?: return
        _state.value =
            RestoreState.Choosing(
                choosing.profiles.mapIndexed { at, it -> if (at == index) it.copy(chosen = !it.chosen) else it },
            )
    }

    /** Asks once more before replacing a profile that's here. */
    public fun restore() {
        val choosing = _state.value as? RestoreState.Choosing ?: return
        val backup = backup ?: return
        if (!choosing.canRestore) return
        if (choosing.replaces && !choosing.confirming) {
            _state.value = choosing.copy(confirming = true)
            return
        }
        val chosen = backup.profiles.filterIndexed { index, _ -> choosing.profiles[index].chosen }
        _state.value = RestoreState.Running
        viewModelScope.launch {
            _state.value =
                try {
                    RestoreState.Done(restoreProfiles(backup, chosen)).also { this@RestoreViewModel.backup = null }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    RestoreState.Failed(e.toUiError())
                }
        }
    }

    /** Back to the start, with nothing kept of the backup. */
    public fun reset() {
        if (_state.value == RestoreState.Running) return
        backup = null
        _state.value = RestoreState.Idle
    }

    private suspend fun List<CopiedProfile>.offered(): List<BackedUpProfile> {
        val here = restoreProfiles.here()
        return map { BackedUpProfile(it.name, it.color, it.kids, replaces = it.id in here, chosen = true) }
    }
}
