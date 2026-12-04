package app.zapitch.presentation.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.PinChange
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.ProfileStore
import app.zapitch.domain.port.SourceStore
import app.zapitch.domain.usecase.ChangePin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

public data class SourceChoice(
    val id: SourceId,
    val name: String,
    val selected: Boolean,
)

public data class ProfileEditorUiState(
    val loaded: Boolean = false,
    val isNew: Boolean = true,
    val name: String = "",
    val color: ProfileColor = ProfileColor.entries.first(),
    val sources: List<SourceChoice> = emptyList(),
    val hasPin: Boolean = false,
    val kids: Boolean = false,
    /** While a new PIN is being typed. */
    val newPin: NewPinStep? = null,
    val newPinTyped: Int = 0,
    val removeRequested: Boolean = false,
    val finished: Boolean = false,
)

/** Edits [profileId], or creates a profile when it's null. */
public class ProfileEditorViewModel(
    private val profileId: ProfileId?,
    private val profiles: ProfileStore,
    sources: SourceStore,
    private val changePin: ChangePin,
) : ViewModel() {
    private data class Draft(
        val loaded: Boolean = false,
        val name: String = "",
        val color: ProfileColor = ProfileColor.entries.first(),
        val selected: Set<SourceId> = emptySet(),
        val hadPin: Boolean = false,
        val wasKids: Boolean = false,
        val pin: PinChange = PinChange.Keep,
        val kids: Boolean = false,
        val newPin: NewPin? = null,
        /** Kids was turned on without a PIN, so it waits for one. */
        val kidsOnceChosen: Boolean = false,
        val removeRequested: Boolean = false,
        val finished: Boolean = false,
    ) {
        val hasPin: Boolean get() = pin is PinChange.Set || (hadPin && pin != PinChange.Remove)
    }

    private var finishing = false
    private val draft = MutableStateFlow(Draft())

    public val state: StateFlow<ProfileEditorUiState> =
        combine(draft, sources.sources()) { draft, all ->
            ProfileEditorUiState(
                loaded = draft.loaded,
                isNew = profileId == null,
                name = draft.name,
                color = draft.color,
                sources = all.map { SourceChoice(it.id, it.name, it.id in draft.selected) },
                hasPin = draft.hasPin,
                kids = draft.kids,
                newPin = draft.newPin?.step,
                newPinTyped = draft.newPin?.typedCount ?: 0,
                removeRequested = draft.removeRequested,
                finished = draft.finished,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ProfileEditorUiState(isNew = profileId == null))

    init {
        viewModelScope.launch {
            val all = profiles.profiles().first()
            val existing = all.firstOrNull { it.id == profileId }
            draft.value =
                if (existing != null) {
                    Draft(
                        true,
                        existing.name,
                        existing.color,
                        existing.sources,
                        hadPin = existing.hasPin,
                        wasKids = existing.kids,
                        kids = existing.kids,
                    )
                } else {
                    Draft(
                        true,
                        color = unusedColor(all),
                        selected =
                            sources
                                .sources()
                                .first()
                                .map { it.id }
                                .toSet(),
                    )
                }
        }
    }

    public fun rename(name: String): Unit = draft.update { it.copy(name = name) }

    public fun nextColor() {
        val colors = ProfileColor.entries
        draft.update { it.copy(color = colors[(it.color.ordinal + 1) % colors.size]) }
    }

    public fun toggle(source: SourceId): Unit =
        draft.update {
            it.copy(selected = if (source in it.selected) it.selected - source else it.selected + source)
        }

    /** A kids profile can't be without a PIN, so turning it on asks for one first if there's none. */
    public fun toggleKids(): Unit =
        draft.update {
            when {
                it.kids -> it.copy(kids = false)
                it.hasPin -> it.copy(kids = true)
                else -> it.copy(newPin = NewPin(), kidsOnceChosen = true)
            }
        }

    public fun choosePin(): Unit = draft.update { it.copy(newPin = NewPin()) }

    public fun pinDigit(digit: Int): Unit =
        draft.update { current ->
            val typed = current.newPin?.type(digit) ?: return@update current
            val chosen = typed.chosen ?: return@update current.copy(newPin = typed)
            current.copy(
                pin = PinChange.Set(chosen),
                kids = current.kids || current.kidsOnceChosen,
                newPin = null,
                kidsOnceChosen = false,
            )
        }

    public fun pinDelete(): Unit = draft.update { it.copy(newPin = it.newPin?.delete()) }

    public fun cancelPin(): Unit = draft.update { it.copy(newPin = null, kidsOnceChosen = false) }

    public fun removePin(): Unit = draft.update { if (it.kids) it else it.copy(pin = PinChange.Remove) }

    public fun save() {
        val current = draft.value
        val name = current.name.trim()
        if (name.isEmpty() || current.newPin != null) return
        finishWith {
            val id =
                if (profileId == null) {
                    profiles.create(name, current.color, current.selected)
                } else {
                    profiles.update(Profile(profileId, name, current.color, current.selected))
                    profileId
                }
            if (current.pin != PinChange.Keep ||
                current.kids != current.wasKids
            ) {
                changePin(id, current.pin, current.kids)
            }
        }
    }

    /** Removing erases favorites and history, so it takes a second press. */
    public fun requestRemove() {
        if (profileId == null) return
        if (!draft.value.removeRequested) {
            draft.update { it.copy(removeRequested = true) }
            return
        }
        finishWith { profiles.remove(profileId) }
    }

    /** Runs once, so a second press while saving changes nothing. */
    private fun finishWith(change: suspend () -> Unit) {
        if (finishing) return
        finishing = true
        viewModelScope.launch {
            change()
            draft.update { it.copy(finished = true) }
        }
    }

    private fun unusedColor(all: List<Profile>): ProfileColor {
        val used = all.map { it.color }.toSet()
        return ProfileColor.entries.firstOrNull { it !in used } ?: ProfileColor.entries.first()
    }
}
