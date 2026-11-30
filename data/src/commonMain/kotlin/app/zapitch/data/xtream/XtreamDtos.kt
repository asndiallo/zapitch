package app.zapitch.data.xtream

import app.zapitch.data.provider.LenientString
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class LoginDto(
    @SerialName("user_info") val user: UserDto? = null,
    @SerialName("server_info") val server: ServerDto? = null,
)

@Serializable
internal data class UserDto(
    val auth: LenientString = "",
    val status: LenientString = "",
)

@Serializable
internal data class CategoryDto(
    @SerialName("category_id") val id: LenientString = "",
    @SerialName("category_name") val name: LenientString = "",
)

@Serializable
internal data class ChannelDto(
    @SerialName("stream_id") val id: LenientString = "",
    @SerialName("category_id") val categoryId: LenientString = "",
    val name: LenientString = "",
    @SerialName("stream_icon") val logo: LenientString = "",
    @SerialName("epg_channel_id") val guideId: LenientString = "",
    @SerialName("tv_archive") val archive: LenientString = "",
    @SerialName("tv_archive_duration") val archiveDays: LenientString = "",
)

@Serializable
internal data class ServerDto(
    @SerialName("timezone") val timeZone: LenientString = "",
)

@Serializable
internal data class ListingsDto(
    @SerialName("epg_listings") val listings: List<ListingDto> = emptyList(),
)

@Serializable
internal data class ListingDto(
    val title: LenientString = "",
    val description: LenientString = "",
    @SerialName("start_timestamp") val start: LenientString = "",
    @SerialName("stop_timestamp") val end: LenientString = "",
    @SerialName("has_archive") val recorded: LenientString = "",
)
