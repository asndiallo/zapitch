package app.zapitch.domain.usecase

import app.zapitch.domain.catalog.QualityParser
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.Station
import app.zapitch.domain.port.CatalogReader
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.port.UserLibrary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest

/** Lists channels with the qualities of each station together, unless the user turned that off. */
public class ObserveStations(
    private val catalog: CatalogReader,
    private val library: UserLibrary,
    private val settings: PlaybackSettingsStore,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    public operator fun invoke(query: ChannelQuery): Flow<List<Station>> =
        combine(
            catalog.channels(query),
            library.chosenVariants(),
            settings.settings.map { it.groupQualities }.distinctUntilChanged(),
            ::Triple,
        ).mapLatest { (channels, chosen, grouped) ->
            if (grouped) group(channels, chosen) else channels.map { single(it) }
        }

    /** Each station takes the place of its first channel. */
    private suspend fun group(
        channels: List<Channel>,
        chosen: Set<ChannelKey>,
    ): List<Station> {
        val variants = catalog.variantsOf(channels).groupBy(::stationKey)
        return channels
            .distinctBy { stationKey(it) ?: it.key }
            .map { channel ->
                val own = stationKey(channel)?.let { variants[it] }.orEmpty()
                if (own.size > 1) station(own, chosen) else single(channel)
            }
    }

    private fun station(
        channels: List<Channel>,
        chosen: Set<ChannelKey>,
    ): Station {
        val bestFirst = channels.sortedByDescending { it.variant?.rank ?: 0 }
        return Station(
            name = QualityParser.parse(bestFirst.first().name).title,
            variants = bestFirst,
            preferred = bestFirst.firstOrNull { it.key in chosen } ?: bestFirst.first(),
        )
    }

    private fun single(channel: Channel) = Station(channel.name, listOf(channel), channel)

    private fun stationKey(channel: Channel): Any? = channel.variant?.let { channel.key.source to it.stem }
}
