package app.zapitch.presentation.pairing

import app.zapitch.presentation.signin.SignInField
import app.zapitch.presentation.signin.SignInMethod

/** Sign-in details the user typed on their phone. */
public data class SignInSubmission(
    val method: SignInMethod,
    val values: Map<SignInField, String>,
) {
    override fun toString(): String = "SignInSubmission(redacted)"
}

/** The phone can't reach this device, for example because there is no network. */
public class PairingUnavailableException : Exception("pairing unavailable")

public fun interface PairingHost<T> {
    /**
     * Waits for one thing sent from a phone. [onReady] gets the address to show as a QR code, which holds a secret. Cancelling
     * stops listening.
     */
    public suspend fun receive(onReady: (address: String) -> Unit): T
}
