package app.zapitch.domain.model

/** A list of channels the user can browse. */
public sealed interface ChannelQuery {
    public data class InCategory(
        val category: CategoryKey,
    ) : ChannelQuery

    public data class Search(
        val text: String,
    ) : ChannelQuery

    /** These channels, in this order, such as the ones showing a match. */
    public data class Exactly(
        val channels: List<ChannelKey>,
    ) : ChannelQuery

    /** A country's channels that show something between the two, as far as the guide knows. */
    public data class WithGuide(
        val group: String,
        val fromMillis: Long,
        val toMillis: Long,
    ) : ChannelQuery

    public data object Favorites : ChannelQuery

    public data object Recent : ChannelQuery
}
