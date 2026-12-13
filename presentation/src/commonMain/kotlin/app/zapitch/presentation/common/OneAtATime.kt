package app.zapitch.presentation.common

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Work of which a second start, while the first still runs, does nothing. */
internal class OneAtATime(
    private val scope: CoroutineScope,
) {
    private val _operation = MutableStateFlow<Operation>(Operation.Idle)
    val operation: StateFlow<Operation> = _operation.asStateFlow()

    fun run(block: suspend () -> Unit) {
        val before = _operation.value
        if (before == Operation.Running || !_operation.compareAndSet(before, Operation.Running)) return
        scope.launch { runOperation({ _operation.value = it }, block) }
    }
}
