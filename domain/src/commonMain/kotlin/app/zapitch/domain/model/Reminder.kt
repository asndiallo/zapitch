package app.zapitch.domain.model

/** A programme someone wants to be told about, with what was shown when they asked. */
public data class Reminder(
    val channel: ChannelKey,
    val channelName: String,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
) {
    public fun isOn(atMillis: Long): Boolean = atMillis in startMillis until endMillis

    /** The same programme on the same channel, whatever its title says now. */
    public fun sameAs(other: Reminder): Boolean = channel == other.channel && startMillis == other.startMillis
}
