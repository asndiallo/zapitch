package app.zapitch.data.xtream

import app.zapitch.data.provider.LenientString
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
internal data class MovieDto(
    @SerialName("stream_id") val id: LenientString = "",
    val name: LenientString = "",
    @SerialName("stream_icon") val poster: LenientString = "",
    val rating: LenientString = "",
    @SerialName("category_id") val categoryId: LenientString = "",
    @SerialName("category_ids") val categoryIds: JsonElement? = null,
    @SerialName("container_extension") val extension: LenientString = "",
    /** Epoch seconds. */
    val added: LenientString = "",
)

@Serializable
internal data class ShowDto(
    @SerialName("series_id") val id: LenientString = "",
    val name: LenientString = "",
    @SerialName("cover") val poster: LenientString = "",
    val rating: LenientString = "",
    @SerialName("category_id") val categoryId: LenientString = "",
    @SerialName("category_ids") val categoryIds: JsonElement? = null,
    @SerialName("releaseDate") val releaseDate: LenientString = "",
    val genre: LenientString = "",
    /** Epoch seconds; moves when an episode is added. */
    @SerialName("last_modified") val lastModified: LenientString = "",
)

/** Servers send an empty list in place of an object they don't have, so parts are read one by one. */
@Serializable
internal data class MovieInfoDto(
    val info: JsonElement? = null,
)

@Serializable
internal data class ShowInfoDto(
    val info: JsonElement? = null,
    val episodes: JsonElement? = null,
)

@Serializable
internal data class InfoDto(
    val plot: LenientString = "",
    val description: LenientString = "",
    val genre: LenientString = "",
    val cast: LenientString = "",
    val actors: LenientString = "",
    @SerialName("duration_secs") val durationSeconds: LenientString = "",
    val director: LenientString = "",
    @SerialName("backdrop_path") val backdrop: JsonElement? = null,
    /** A movie's poster, or an episode's still. */
    @SerialName("movie_image") val image: LenientString = "",
)

@Serializable
internal data class EpisodeDto(
    val id: LenientString = "",
    @SerialName("episode_num") val number: LenientString = "",
    val title: LenientString = "",
    val season: LenientString = "",
    @SerialName("container_extension") val extension: LenientString = "",
    val info: JsonElement? = null,
)
