package app.zapitch.domain.model

/** Wrong PINs in a row, and when the next try is allowed. Kept with the profile, so a restart doesn't reset them. */
public data class PinTries(
    val failures: Int = 0,
    val blockedUntilMillis: Long = 0,
)
