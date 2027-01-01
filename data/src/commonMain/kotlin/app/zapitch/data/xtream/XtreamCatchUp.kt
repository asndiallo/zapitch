package app.zapitch.data.xtream

import app.zapitch.data.provider.CatchUpAdapter
import app.zapitch.data.provider.providerJson
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderAccount.Xtream
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.StreamSpec
import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.io.decodeFromSource
import kotlin.io.encoding.Base64
import kotlin.time.Instant

/** Recordings are addressed by when they started on the server's clock. */
@OptIn(ExperimentalSerializationApi::class)
internal class XtreamCatchUp(
    private val api: XtreamApi,
) : CatchUpAdapter<Xtream> {
    override suspend fun recordings(
        account: Xtream,
        stream: StreamSpec,
    ): List<Programme> =
        api.request(account, "get_simple_data_table", "stream_id" to stream.ref) { source ->
            providerJson
                .decodeFromSource<ListingsDto>(source)
                .listings
                .filter { it.recorded == "1" }
                .mapNotNull { it.toProgramme() }
        }

    override suspend fun locate(
        account: Xtream,
        stream: StreamSpec,
        programme: Programme,
        format: StreamFormat,
        nowMillis: Long,
    ): StreamLocation {
        val start = Instant.fromEpochMilliseconds(programme.startMillis).toLocalDateTime(serverZone(account))
        val minutes = (programme.endMillis - programme.startMillis + MINUTE_MILLIS - 1) / MINUTE_MILLIS
        val file = "$minutes/${format(start)}/${stream.ref}.${format.extension}"
        return StreamLocation(api.streamUrl(account, "timeshift", file))
    }

    /** Asked each time, because a source can move to another server. */
    private suspend fun serverZone(account: Xtream): TimeZone {
        val name = api.request(account, action = null) { providerJson.decodeFromSource<LoginDto>(it) }.server?.timeZone
        return try {
            TimeZoneContext.System.get(name.orEmpty())
        } catch (_: IllegalTimeZoneException) {
            TimeZone.UTC
        }
    }

    private fun format(time: LocalDateTime): String {
        val two = { number: Int -> number.toString().padStart(2, '0') }
        return "${time.year}-${two(time.month.number)}-${two(time.day)}:${two(time.hour)}-${two(time.minute)}"
    }

    private fun ListingDto.toProgramme(): Programme? {
        val start = start.toLongOrNull() ?: return null
        val end = end.toLongOrNull() ?: return null
        return Programme(
            decode(title),
            decode(description).ifEmpty { null },
            start * SECOND_MILLIS,
            end * SECOND_MILLIS,
        )
    }

    /** Some servers send plain text instead. */
    private fun decode(text: String): String =
        try {
            Base64.Default
                .withPadding(Base64.PaddingOption.PRESENT_OPTIONAL)
                .decode(text.trim())
                .decodeToString(throwOnInvalidSequence = true)
        } catch (_: IllegalArgumentException) {
            text
        } catch (_: CharacterCodingException) {
            text
        }.trim()

    private companion object {
        const val SECOND_MILLIS = 1_000L
        const val MINUTE_MILLIS = 60_000L
    }
}
