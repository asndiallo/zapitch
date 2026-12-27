package app.zapitch.presentation.guide

import app.zapitch.domain.model.GuideKey
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.Station
import app.zapitch.domain.model.guideKey
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.GuideReader
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.common.minuteTicks
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest

public data class NowNext(
    val now: Programme? = null,
    val next: Programme? = null,
    /** What follows [next]. */
    val later: Programme? = null,
)

/** What's on, kept up to date as time passes and guides arrive. */
public class GuideNow(
    private val reader: GuideReader,
    private val clock: Clock,
) {
    private val moments: Flow<Long> = combine(reader.changes(), minuteTicks(clock)) { _, now -> now }

    /** Adds what's on to the stations of [states], which are shown without it until it's known. */
    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun <T> fill(
        states: Flow<T>,
        items: (T) -> List<StationItem>,
        update: (T, List<StationItem>) -> T,
    ): Flow<T> =
        flow {
            var known = emptyMap<GuideKey, Programme>()

            fun filled(state: T): T =
                update(state, items(state).map { item -> item.copy(now = item.station.guideKey?.let(known::get)) })
            emitAll(
                states.transformLatest { state ->
                    emit(filled(state))
                    val keys = items(state).mapNotNull { it.station.guideKey }.toSet()
                    if (keys.isEmpty()) return@transformLatest
                    moments.collect { now ->
                        val found = reader.programmes(keys, now, now + 1)
                        known = found.mapNotNull { (key, all) -> on(all, now)?.let { key to it } }.toMap()
                        emit(filled(state))
                    }
                },
            )
        }

    public fun of(station: Station): Flow<NowNext> {
        val key = station.guideKey ?: return flowOf(NowNext())
        return moments.map { now ->
            val all = reader.programmes(setOf(key), now, now + AHEAD_MILLIS)[key].orEmpty()
            val ahead = all.filter { it.startMillis > now }
            NowNext(on(all, now), ahead.getOrNull(0), ahead.getOrNull(1))
        }
    }

    private fun on(
        programmes: List<Programme>,
        now: Long,
    ): Programme? = programmes.firstOrNull { it.isOn(now) }

    private companion object {
        const val AHEAD_MILLIS = 12L * 60 * 60 * 1000
    }
}
