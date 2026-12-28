package app.zapitch.data.sql

import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.Season
import app.zapitch.domain.model.TitleDetails
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** A title's details as text to keep. Names are short, as a long show repeats them a thousand times. */
internal object TitleDetailsText {
    // What's missing takes no room, and what a later version added doesn't stop this one.
    private val json = Json { ignoreUnknownKeys = true }

    fun write(details: TitleDetails): String = json.encodeToString(DetailsDto.of(details))

    /** Null when it can't be read, so it's asked for again. */
    fun read(text: String): TitleDetails? =
        try {
            json.decodeFromString<DetailsDto>(text).toDetails()
        } catch (_: SerializationException) {
            null
        }

    @Serializable
    private data class DetailsDto(
        @SerialName("p") val plot: String? = null,
        @SerialName("g") val genre: String? = null,
        @SerialName("c") val cast: String? = null,
        @SerialName("t") val durationSeconds: Int? = null,
        @SerialName("b") val backdropUrl: String? = null,
        @SerialName("d") val director: String? = null,
        @SerialName("s") val seasons: List<SeasonDto> = emptyList(),
    ) {
        fun toDetails() =
            TitleDetails(
                plot = plot,
                genre = genre,
                cast = cast,
                durationSeconds = durationSeconds,
                seasons = seasons.map { it.toSeason() },
                backdropUrl = backdropUrl,
                director = director,
            )

        companion object {
            fun of(details: TitleDetails) =
                DetailsDto(
                    plot = details.plot,
                    genre = details.genre,
                    cast = details.cast,
                    durationSeconds = details.durationSeconds,
                    backdropUrl = details.backdropUrl,
                    director = details.director,
                    seasons = details.seasons.map { SeasonDto(it.number, it.episodes.map(EpisodeDto::of)) },
                )
        }
    }

    @Serializable
    private data class SeasonDto(
        @SerialName("n") val number: Int,
        @SerialName("e") val episodes: List<EpisodeDto>,
    ) {
        fun toSeason() = Season(number, episodes.map { it.toEpisode() })
    }

    @Serializable
    private data class EpisodeDto(
        @SerialName("i") val id: Long,
        @SerialName("s") val season: Int,
        @SerialName("n") val number: Int,
        @SerialName("a") val name: String,
        @SerialName("x") val extension: String,
        @SerialName("t") val durationSeconds: Int? = null,
        @SerialName("u") val imageUrl: String? = null,
        @SerialName("p") val plot: String? = null,
    ) {
        fun toEpisode() = Episode(id, season, number, name, extension, durationSeconds, imageUrl, plot)

        companion object {
            fun of(episode: Episode) =
                EpisodeDto(
                    episode.id,
                    episode.season,
                    episode.number,
                    episode.name,
                    episode.extension,
                    episode.durationSeconds,
                    episode.imageUrl,
                    episode.plot,
                )
        }
    }
}
