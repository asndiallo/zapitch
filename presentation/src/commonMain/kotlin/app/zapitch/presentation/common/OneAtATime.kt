package app.zapitch.presentation.common

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Work of which a second start, while the first still runs, does nothing. */
internal class OneAtATime(
    private val scope: CoroutineScope,
) {
    private val _operation = MutableStateFlow<Operation>(Operation.Idle)
    val operation: StateFlow<Operation> = _operation.asStateFlow()

    /** Whether it started. */
    fun run(block: suspend () -> Unit): Boolean {
        val before = _operation.value
        if (before == Operation.Running || !_operation.compareAndSet(before, Operation.Running)) return false
        scope.launch { runOperation({ _operation.value = it }, block) }
        return true
    }

    /**
     * Starts [block] if it's still due once nothing runs: what runs may have started before it was. Waits only for
     * that, and whoever waits can leave.
     */
    suspend fun runWhenFree(
        isDue: suspend () -> Boolean,
        block: suspend () -> Unit,
    ) {
        while (isDue() && !run(block)) _operation.first { it != Operation.Running }
    }
}
