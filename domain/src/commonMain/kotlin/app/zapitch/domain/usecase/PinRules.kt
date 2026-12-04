package app.zapitch.domain.usecase

public object PinRules {
    public const val LENGTH: Int = 4

    public fun isValid(digits: String): Boolean = digits.length == LENGTH && digits.all { it in '0'..'9' }
}
