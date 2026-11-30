package app.zapitch.data.portal

import app.zapitch.data.provider.LenientString
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class Envelope<T>(
    val js: T,
)

@Serializable
internal data class TokenDto(
    val token: LenientString = "",
)

@Serializable
internal data class ProfileDto(
    val id: LenientString = "",
    val blocked: LenientString = "",
)

@Serializable
internal data class GenreDto(
    val id: LenientString = "",
    val title: LenientString = "",
)

@Serializable
internal data class ChannelsDto(
    val data: List<ChannelDto> = emptyList(),
)

@Serializable
internal data class ChannelDto(
    val id: LenientString = "",
    val name: LenientString = "",
    val cmd: LenientString = "",
    @SerialName("tv_genre_id") val genreId: LenientString = "",
    val logo: LenientString = "",
)

@Serializable
internal data class LinkDto(
    val cmd: LenientString = "",
)

@Serializable
internal data class GuideDto(
    val data: Map<String, List<ProgrammeDto>> = emptyMap(),
)

@Serializable
internal data class ProgrammeDto(
    @SerialName("name") val title: LenientString = "",
    @SerialName("descr") val description: LenientString = "",
    @SerialName("start_timestamp") val start: LenientString = "",
    @SerialName("stop_timestamp") val end: LenientString = "",
)
