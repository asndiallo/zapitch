package app.zapitch.presentation.pairing

public sealed interface PairingState {
    public data object Off : PairingState

    public data class Ready(
        val address: String,
    ) : PairingState {
        override fun toString(): String = "Ready(redacted)"
    }

    public data object Received : PairingState

    public data object Expired : PairingState

    public data object Unavailable : PairingState
}
