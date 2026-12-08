package app.zapitch.domain.model

/** What a list shows as one row: a channel in all of its qualities, best first. */
public data class Station(
    val name: String,
    val variants: List<Channel>,
    val preferred: Channel,
) {
    init {
        require(preferred in variants) { "preferred must be a variant" }
    }

    /**
     * The same for a station whichever quality is preferred, so lists can keep their place. A quality listed on its own
     * shares its stem with the others, so it goes by its own key.
     */
    val id: String
        get() =
            preferred.variant?.takeIf { variants.size > 1 }?.let { "${preferred.key.source.value}/${it.stem}" }
                ?: preferred.key.toString()

    public operator fun contains(channel: ChannelKey): Boolean = variants.any { it.key == channel }
}
