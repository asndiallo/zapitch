package app.zapitch.presentation.copy

public sealed interface CopyState {
    /** Nothing can be had from this device. */
    public data object Off : CopyState

    public data object Starting : CopyState

    public data class Waiting(
        val address: String,
    ) : CopyState

    /** Whether the other device shows the same [code] is for the person to say. */
    public data class Matching(
        val code: String,
    ) : CopyState

    public data object Sending : CopyState

    public data object Sent : CopyState

    public data object Expired : CopyState

    public data object Unavailable : CopyState

    public data object Failed : CopyState
}
