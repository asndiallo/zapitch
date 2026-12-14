package app.zapitch.presentation.sync

import app.zapitch.domain.model.PairedDevice
import app.zapitch.presentation.copy.CopyFailedException
import app.zapitch.presentation.copy.CopyStep
import app.zapitch.presentation.copy.CopyUnavailableException

public interface PairHost {
    /**
     * Waits for one device on the same network, and keeps it as a paired one once [confirmed] returns. Cancelling
     * stops listening.
     *
     * @throws CopyUnavailableException when no device can reach this one.
     * @throws CopyFailedException when the one found left, or couldn't be kept.
     */
    public suspend fun pair(
        onStep: (CopyStep) -> Unit,
        confirmed: suspend () -> Unit,
    ): PairedDevice
}
