package app.zapitch.presentation.sync

public sealed interface PairState {
    /** No device can pair with this one. */
    public data object Off : PairState

    public data object Starting : PairState

    public data class Waiting(
        val address: String,
    ) : PairState

    /** Whether the other device shows the same [code] is for the person to say. */
    public data class Matching(
        val code: String,
    ) : PairState

    /** Agreed here, and not yet on the other device. */
    public data object Finishing : PairState

    public data class Paired(
        val name: String,
    ) : PairState

    public data object Expired : PairState

    public data object Unavailable : PairState

    public data object Failed : PairState
}
