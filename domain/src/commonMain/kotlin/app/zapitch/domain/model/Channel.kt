package app.zapitch.domain.model

public data class Channel(
    val key: ChannelKey,
    val name: String,
    val logoUrl: String?,
    val guideId: String?,
    val archiveDays: Int,
    val stream: StreamSpec,
    val variant: Variant? = null,
)
