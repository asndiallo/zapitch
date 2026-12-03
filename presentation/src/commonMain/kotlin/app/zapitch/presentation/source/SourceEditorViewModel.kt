package app.zapitch.presentation.source

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.SourceStore
import app.zapitch.domain.usecase.EditSource
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.runOperation
import app.zapitch.presentation.signin.SourceName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Holds an address, which can contain a login, so it redacts [toString]. */
public data class SourceEditorUiState(
    val loaded: Boolean = false,
    val name: String = "",
    /** Null when there's none to change. */
    val address: String? = null,
    /** Guides besides the provider's, preferred in this order. */
    val guides: List<String> = emptyList(),
    val operation: Operation = Operation.Idle,
) {
    override fun toString(): String = "SourceEditorUiState(redacted)"
}

public class SourceEditorViewModel(
    private val source: SourceId,
    private val sources: SourceStore,
    private val editSource: EditSource,
    private val guides: GuideAddresses,
    /** Called when the guides changed, so they're downloaded. */
    private val onGuidesSaved: () -> Unit,
) : ViewModel() {
    private var savedName = ""
    private var savedAddress: String? = null
    private var savedGuides = emptyList<String>()
    private val _state = MutableStateFlow(SourceEditorUiState())
    public val state: StateFlow<SourceEditorUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            savedName =
                sources
                    .sources()
                    .first()
                    .firstOrNull { it.id == source }
                    ?.name
                    .orEmpty()
            savedAddress = editSource.addressOf(source)
            savedGuides = guides.of(source)
            _state.value = SourceEditorUiState(loaded = true, savedName, savedAddress, savedGuides)
        }
    }

    public fun rename(name: String): Unit = _state.update { it.copy(name = name) }

    public fun readdress(address: String): Unit =
        _state.update { if (it.address == null) it else it.copy(address = address) }

    /** False when [address] isn't a web address, or is there already. */
    public fun addGuide(address: String): Boolean {
        val added = address.trim()
        val web = added.startsWith("http://", ignoreCase = true) || added.startsWith("https://", ignoreCase = true)
        if (!web || added in _state.value.guides) return false
        _state.update { it.copy(guides = it.guides + added) }
        return true
    }

    public fun removeGuide(address: String): Unit = _state.update { it.copy(guides = it.guides - address) }

    /** The name is saved only with the address, so a failure leaves everything as it was. */
    public fun save() {
        val current = _state.value
        val running = current.operation == Operation.Running || current.operation == Operation.Done
        if (running || !current.loaded || current.name.isBlank()) return
        _state.update { it.copy(operation = Operation.Running) }
        viewModelScope.launch {
            runOperation({ step -> _state.update { it.copy(operation = step) } }) {
                current.address?.let { editSource.move(source, it) }
                editSource.rename(source, newName(current.name.trim()))
                if (current.guides != savedGuides) {
                    guides.save(source, current.guides)
                    savedGuides = current.guides
                    onGuidesSaved()
                }
            }
        }
    }

    /** A source nobody named carries its server's name, which would now be wrong. */
    private suspend fun newName(name: String): String {
        val before = savedAddress?.let(SourceName::ofAddress)
        val after = editSource.addressOf(source)?.let(SourceName::ofAddress)
        return if (name == savedName && name == before && after != null) after else name
    }
}
