package app.zapitch.presentation.lock

public data class PinUiState(
    /** How many digits are typed, shown as dots. The digits themselves never leave the view model. */
    val typed: Int = 0,
    /** Set after a wrong PIN: how many more are allowed before a wait. */
    val triesLeft: Int? = null,
    /** While too many wrong PINs make it wait. */
    val waitSeconds: Long? = null,
    val canRecover: Boolean = false,
    val recovering: Boolean = false,
    val wrongPassword: Boolean = false,
    val unlocked: Boolean = false,
)
