package app.zapitch.presentation.sync

import app.zapitch.domain.model.PairedDevice

public interface PairHost {
    /**
     * Waits for one device on the same network, and keeps it as a paired one once [confirmed] returns. Cancelling
     * stops listening.
     *
     * @throws PairUnavailableException when no device can reach this one.
     * @throws PairFailedException when the one found left, or couldn't be kept.
     */
    public suspend fun pair(
        onStep: (PairStep) -> Unit,
        confirmed: suspend () -> Unit,
    ): PairedDevice
}

public sealed interface PairStep {
    /** Other devices can find this one, or be given [address]. */
    public data class Ready(
        val address: String,
    ) : PairStep

    /** A device shows [code] too, unless someone is between the two. */
    public data class Found(
        val code: String,
    ) : PairStep
}

/** This device can't be reached by others, for example because there is no network. */
public class PairUnavailableException : Exception("pairing unavailable")

public class PairFailedException : Exception("pairing failed")
