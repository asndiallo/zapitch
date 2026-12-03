package app.zapitch.presentation.player

/** The digits typed to go to a favorite by its number. */
public object ChannelNumber {
    /** Enough for 999 favorites. More digits start over from the newest ones, as a TV does. */
    public const val MAX_DIGITS: Int = 3

    /** What's typed after [digit]. Leading zeros mean nothing, so they're dropped. */
    public fun type(
        typed: String,
        digit: Int,
    ): String = (typed + digit).takeLast(MAX_DIGITS).trimStart('0')

    /** True when no more digits could make a number up to [count], so there's no need to wait for another. */
    public fun complete(
        typed: String,
        count: Int,
    ): Boolean {
        val number = typed.toIntOrNull() ?: return false
        return typed.length == MAX_DIGITS || number * 10 > count
    }
}
