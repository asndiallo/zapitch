package app.zapitch.presentation.common

import kotlinx.coroutines.CancellationException

/** Progress of a one-off action such as signing in. */
public sealed interface Operation {
    public data object Idle : Operation

    public data object Running : Operation

    public data object Done : Operation

    public data class Failed(
        val error: UiError,
    ) : Operation
}

/** Runs [block] and reports every step, turning unexpected failures into [Operation.Failed]. */
internal suspend fun runOperation(
    report: (Operation) -> Unit,
    block: suspend () -> Unit,
) {
    report(Operation.Running)
    try {
        block()
        report(Operation.Done)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        report(Operation.Failed(e.toUiError()))
    }
}
