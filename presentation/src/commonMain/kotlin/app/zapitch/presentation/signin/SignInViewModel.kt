package app.zapitch.presentation.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.usecase.AddSource
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.runOperation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Adds a source to [profile], or to a new first profile when there is none. */
public class SignInViewModel(
    private val addSource: AddSource,
    private val profile: ProfileId?,
    private val firstProfileName: String,
) : ViewModel() {
    private val _operation = MutableStateFlow<Operation>(Operation.Idle)
    public val operation: StateFlow<Operation> = _operation.asStateFlow()

    public fun submit(
        method: SignInMethod,
        values: Map<SignInField, String>,
    ) {
        if (_operation.value == Operation.Running) return
        val account = method.account(values) ?: return
        _operation.value = Operation.Running
        viewModelScope.launch {
            runOperation({ _operation.value = it }) {
                addSource(account, SourceName.of(account), profile, firstProfileName)
            }
        }
    }
}
