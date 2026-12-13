package app.zapitch.presentation.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.DeviceCopy
import app.zapitch.domain.model.LockedAction
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.usecase.ProfileLock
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
    /** One of its sources isn't in the backup, so replacing what's here with it would lose favorites. */
    val incomplete: Boolean = false,
    /** Whose PIN to ask for before [RestoreViewModel.unlock], or null when it may be chosen at once. */
    val locked: Profile? = null,
) {
    val canBeChosen: Boolean get() = !(replaces && incomplete)
}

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

/**
 * Puts back the profiles the person chooses from the text of a backup, which [read] understands. Replacing someone
 * else's profile needs its PIN, as editing it does, unless [watching] as it.
 */
public class RestoreViewModel(
    private val restoreProfiles: RestoreProfiles,
    private val watching: ProfileId?,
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
                if (read == null) RestoreState.Unusable else RestoreState.Choosing(read.offered())
        }
    }

    /** Does nothing for one that's locked or can't be chosen. */
    public fun toggle(index: Int): Unit =
        change(index) { if (it.locked == null && it.canBeChosen) it.copy(chosen = !it.chosen) else it }

    /** Chooses one whose PIN was given. */
    public fun unlock(index: Int): Unit = change(index) { it.copy(locked = null, chosen = it.canBeChosen) }

    private fun change(
        index: Int,
        change: (BackedUpProfile) -> BackedUpProfile,
    ) {
        val choosing = _state.value as? RestoreState.Choosing ?: return
        _state.value =
            RestoreState.Choosing(choosing.profiles.mapIndexed { at, it -> if (at == index) change(it) else it })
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

    private suspend fun DeviceCopy.offered(): List<BackedUpProfile> {
        val here = restoreProfiles.here()
        return profiles.map { profile ->
            val mine = profile.id?.let(here::get)
            val offered =
                BackedUpProfile(
                    profile.name,
                    profile.color,
                    profile.kids,
                    replaces = mine != null,
                    chosen = false,
                    incomplete = !isWhole(profile),
                    locked = mine?.let { ProfileLock.pinNeeded(LockedAction.Edit(it, watching)) },
                )
            offered.copy(chosen = offered.canBeChosen && offered.locked == null)
        }
    }
}
