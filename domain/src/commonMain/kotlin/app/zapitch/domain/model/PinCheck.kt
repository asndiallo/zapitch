package app.zapitch.domain.model

public sealed interface PinCheck {
    public data object Correct : PinCheck

    /** [triesLeft] more wrong PINs are allowed before a wait. */
    public data class Wrong(
        val triesLeft: Int,
    ) : PinCheck

    /** Too many wrong PINs: nothing is checked until [untilMillis]. */
    public data class Blocked(
        val untilMillis: Long,
    ) : PinCheck
}
