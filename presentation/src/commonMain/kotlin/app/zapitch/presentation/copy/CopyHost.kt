package app.zapitch.presentation.copy

/** This device can't be reached by others, for example because there is no network. */
public class CopyUnavailableException : Exception("copy unavailable")

/** A device was found, but the copy couldn't be gathered or sent to it. */
public class CopyFailedException : Exception("copy failed")

public interface CopyHost {
    /**
     * Waits for one device on the same network, and gives it [text] encrypted once [confirmed] returns. Cancelling
     * stops listening, and nothing more can be had.
     *
     * @throws CopyUnavailableException when no device can reach this one.
     * @throws CopyFailedException when the one found can't be given it.
     */
    public suspend fun send(
        text: suspend () -> String,
        onStep: (CopyStep) -> Unit,
        confirmed: suspend () -> Unit,
    )
}

public sealed interface CopyStep {
    /** Other devices can find this one, or be given [address]. */
    public data class Ready(
        val address: String,
    ) : CopyStep

    /** A device shows [code] too, unless someone is between the two. */
    public data class Found(
        val code: String,
    ) : CopyStep
}
