package app.zapitch.presentation.search

import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.GuideReader
import app.zapitch.domain.usecase.ObserveStations
import kotlinx.coroutines.flow.first

/** Finds programmes by title, each once per station rather than once per quality. */
public class ProgrammeFinder(
    private val guide: GuideReader,
    private val observeStations: ObserveStations,
    private val clock: Clock,
) {
    public suspend fun find(text: String): List<FoundProgramme> {
        val now = clock.epochMillis()
        val matches = guide.search(text, now, MAX_MATCHES)
        if (matches.isEmpty()) return emptyList()
        val stations = observeStations(ChannelQuery.Exactly(matches.map { it.channel }.distinct())).first()
        return matches
            .mapNotNull { match ->
                stations.firstOrNull { match.channel in it }?.let {
                    FoundProgramme(
                        it,
                        match.programme,
                        match.programme.isOn(now),
                    )
                }
            }.distinctBy { it.station.id to it.programme.startMillis }
    }

    private companion object {
        /** Qualities of one station count once each, so this leaves room for them. */
        const val MAX_MATCHES = 60
    }
}
