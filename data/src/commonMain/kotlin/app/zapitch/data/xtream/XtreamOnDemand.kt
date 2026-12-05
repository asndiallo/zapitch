package app.zapitch.data.xtream

import app.zapitch.data.provider.OnDemandAdapter
import app.zapitch.data.provider.ProviderImages
import app.zapitch.data.provider.providerJson
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.ProviderAccount.Xtream
import app.zapitch.domain.model.Season
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.ondemand.TitleParser
import kotlinx.io.Source
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.io.decodeFromSource
import kotlinx.serialization.json.io.decodeSourceToSequence

@OptIn(ExperimentalSerializationApi::class)
internal class XtreamOnDemand(
    private val api: XtreamApi,
) : OnDemandAdapter<Xtream> {
    override suspend fun categories(
        account: Xtream,
        kind: TitleKind,
    ): List<CatalogCategory> =
        api.request(
            account,
            when (kind) {
                TitleKind.Movie -> "get_vod_categories"
                TitleKind.Show -> "get_series_categories"
            },
        ) { it.readCategories() }

    override suspend fun titles(
        account: Xtream,
        kind: TitleKind,
        categoryId: String?,
        onBatch: (List<CatalogTitle>) -> Unit,
    ) {
        val parameters = listOfNotNull(categoryId?.let { "category_id" to it }).toTypedArray()
        val action = if (kind == TitleKind.Movie) "get_vod_streams" else "get_series"
        api.request(account, action, *parameters) { source ->
            titlesIn(source, kind).chunked(BATCH_SIZE).forEach(onBatch)
        }
    }

    override suspend fun details(
        account: Xtream,
        kind: TitleKind,
        id: Long,
    ): TitleDetails =
        when (kind) {
            TitleKind.Movie -> {
                api.request(account, "get_vod_info", "vod_id" to "$id") { source ->
                    detailsOf(providerJson.decodeFromSource<MovieInfoDto>(source).info)
                }
            }

            TitleKind.Show -> {
                api.request(account, "get_series_info", "series_id" to "$id") { source ->
                    val show = providerJson.decodeFromSource<ShowInfoDto>(source)
                    detailsOf(show.info).copy(seasons = seasonsOf(show.episodes))
                }
            }
        }

    override fun locate(
        account: Xtream,
        kind: TitleKind,
        id: Long,
        extension: String,
    ): StreamLocation {
        val folder = if (kind == TitleKind.Movie) "movie" else "series"
        return StreamLocation(api.streamUrl(account, folder, "$id.${extension.ifEmpty { DEFAULT_EXTENSION }}"))
    }

    private fun titlesIn(
        source: Source,
        kind: TitleKind,
    ): Sequence<CatalogTitle> =
        when (kind) {
            TitleKind.Movie -> {
                providerJson
                    .decodeSourceToSequence<MovieDto>(source, DecodeSequenceMode.ARRAY_WRAPPED)
                    .mapNotNull { it.toTitle() }
            }

            TitleKind.Show -> {
                providerJson
                    .decodeSourceToSequence<ShowDto>(source, DecodeSequenceMode.ARRAY_WRAPPED)
                    .mapNotNull { it.toTitle() }
            }
        }

    private fun MovieDto.toTitle() =
        title(id, name, poster, rating, categories(categoryId, categoryIds))
            ?.copy(extension = extension, addedAtMillis = epochMillis(added))

    private fun ShowDto.toTitle(): CatalogTitle? {
        val title = title(id, name, poster, rating, categories(categoryId, categoryIds))
        return title?.copy(
            year = title.year ?: releaseDate.take(YEAR_LENGTH).toIntOrNull(),
            genre = genre.takeIf { it.isNotBlank() },
            addedAtMillis = epochMillis(lastModified),
        )
    }

    /** From epoch seconds, as Xtream writes times. Zero and nonsense mean the provider doesn't say. */
    private fun epochMillis(seconds: String): Long? =
        seconds
            .trim()
            .toLongOrNull()
            ?.takeIf { it > 0 }
            ?.times(MILLIS_PER_SECOND)

    private fun title(
        id: String,
        name: String,
        poster: String,
        rating: String,
        categoryIds: List<String>,
    ): CatalogTitle? {
        val number = id.toLongOrNull() ?: return null
        if (name.isBlank()) return null
        val parsed = TitleParser.parse(name)
        return CatalogTitle(
            id = number,
            categoryIds = categoryIds,
            name = parsed.name,
            posterUrl = poster.takeIf { it.startsWith("http") },
            year = parsed.year,
            rating = rating.toDoubleOrNull()?.takeIf { it > 0 },
            quality = parsed.quality,
        )
    }

    private fun categories(
        single: String,
        several: JsonElement?,
    ): List<String> {
        val listed = (several as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        return (listed + single).filter { it.isNotEmpty() }.distinct()
    }

    private fun detailsOf(element: JsonElement?): TitleDetails {
        val info = element.readOr(InfoDto.serializer()) ?: InfoDto()
        return TitleDetails(
            plot = info.plot.ifBlank { info.description }.ifBlank { null },
            genre = info.genre.ifBlank { null },
            cast = info.cast.ifBlank { info.actors }.ifBlank { null },
            durationSeconds = info.durationSeconds.toIntOrNull()?.takeIf { it > 0 },
            backdropUrl = ProviderImages.firstOf(info.backdrop)?.let(ProviderImages::screenSized),
            director = info.director.trim().ifEmpty { null },
        )
    }

    /** Episodes come as an object by season, or as a list of seasons. */
    private fun seasonsOf(element: JsonElement?): List<Season> {
        val lists =
            when (element) {
                is JsonObject -> element.values
                is JsonArray -> element
                else -> emptyList()
            }
        return lists
            .flatMap { (it as? JsonArray).orEmpty() }
            .mapNotNull { it.readOr(EpisodeDto.serializer())?.toEpisode() }
            .groupBy { it.season }
            .map { (number, episodes) -> Season(number, episodes.sortedBy { it.number }) }
            .sortedBy { it.number }
    }

    private fun EpisodeDto.toEpisode(): Episode? {
        val number = id.toLongOrNull() ?: return null
        val details = info.readOr(InfoDto.serializer())
        return Episode(
            id = number,
            season = season.toIntOrNull() ?: 1,
            number = this.number.toIntOrNull() ?: 0,
            name = EpisodeNames.shorten(title),
            extension = extension,
            durationSeconds = details?.durationSeconds?.toIntOrNull()?.takeIf { it > 0 },
            imageUrl = ProviderImages.web(details?.image),
            plot = details?.plot?.trim()?.ifEmpty { null },
        )
    }

    private fun <T> JsonElement?.readOr(serializer: KSerializer<T>): T? =
        try {
            (this as? JsonObject)?.let { providerJson.decodeFromJsonElement(serializer, it) }
        } catch (_: SerializationException) {
            null
        }

    private companion object {
        const val BATCH_SIZE = 500
        const val YEAR_LENGTH = 4
        const val MILLIS_PER_SECOND = 1_000L
        const val DEFAULT_EXTENSION = "mp4"
    }
}
