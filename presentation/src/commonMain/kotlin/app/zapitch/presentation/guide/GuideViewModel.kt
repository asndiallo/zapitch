package app.zapitch.presentation.guide

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Station
import app.zapitch.domain.model.guideKey
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.GuideReader
import app.zapitch.domain.port.ReminderStore
import app.zapitch.domain.usecase.ObserveStations
import app.zapitch.domain.usecase.RefreshGuide
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.minuteTicks
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Favorites, or a country when there's a [group]. */
public data class GuideTab(
    val group: String? = null,
)

public data class GuideRow(
    val station: Station,
    /** Empty until someone gets near it. */
    val programmes: List<Programme> = emptyList(),
)

/** A day to jump to, counted from today: 0 is today. */
public data class GuideDay(
    val offset: Int,
    /** Where choosing it goes: the same time of day as now, which makes its weekday too. */
    val atMillis: Long,
)

public data class GuideUiState(
    val loaded: Boolean = false,
    val tabs: List<GuideTab> = emptyList(),
    val tab: GuideTab? = null,
    val rows: List<GuideRow> = emptyList(),
    val cursor: GuideCursor = GuideCursor(),
    val nowMillis: Long = 0,
    val download: Operation = Operation.Idle,
    /** The list the player zaps through. */
    val query: ChannelQuery = ChannelQuery.Favorites,
    val reminders: List<Reminder> = emptyList(),
    /** The days the guide reaches. */
    val days: List<GuideDay> = emptyList(),
    /** The day the cursor is on, counted from today. */
    val day: Int = 0,
) {
    val row: GuideRow? get() = rows.getOrNull(cursor.row)
    val selected: Programme? get() = row?.programmes?.firstOrNull { it.isOn(cursor.timeMillis) }

    /** Something to be reminded of, rather than watched. */
    val selectedIsLater: Boolean get() = (selected?.startMillis ?: 0) > nowMillis

    val selectedReminded: Boolean get() = reminderOf(row?.station, selected) != null

    public fun isReminded(
        station: Station,
        programme: Programme,
    ): Boolean = reminderOf(station, programme) != null

    internal fun reminderOf(
        station: Station?,
        programme: Programme?,
    ): Reminder? {
        if (station == null || programme == null) return null
        return reminders.firstOrNull { it.startMillis == programme.startMillis && it.channel in station }
    }
}

/** What's on now and later, on channels that have a guide. */
@OptIn(ExperimentalCoroutinesApi::class)
public class GuideViewModel(
    private val sources: Set<SourceId>,
    private val observeStations: ObserveStations,
    private val reader: GuideReader,
    private val downloads: GuideDownloads,
    private val clock: Clock,
    private val reminders: ReminderStore,
    private val zone: () -> TimeZone = TimeZoneContext.System::currentTimeZone,
) : ViewModel() {
    private class Place(
        val tabs: List<GuideTab> = emptyList(),
        val tab: GuideTab? = null,
        val query: ChannelQuery = ChannelQuery.Favorites,
        val stations: List<Station> = emptyList(),
    )

    private val chosenTab = MutableStateFlow<GuideTab?>(null)
    private val cursor = MutableStateFlow(GuideCursor().notBefore(clock.epochMillis()))

    private val place: Flow<Place> =
        combine(reader.changes(), chosenTab) { _, chosen -> chosen }.flatMapLatest(::placeOf)

    /** Rows near the cursor, around its moment: it reloads only on moving half a day away. */
    private data class Slice(
        val page: Int,
        val halfDay: Long,
    )

    private val rows: Flow<Pair<Place, List<GuideRow>>> =
        combine(
            place,
            cursor.map { Slice(it.row / PAGE, it.timeMillis.floorDiv(HALF_DAY_MILLIS)) }.distinctUntilChanged(),
            ::Pair,
        ).mapLatest { (place, slice) -> place to rowsNear(place.stations, slice) }

    public val state: StateFlow<GuideUiState> =
        combine(
            rows,
            cursor,
            minuteTicks(clock),
            downloads.operation,
            reminders.reminders(),
        ) { (place, rows), cursor, now, download, reminders ->
            val shown = cursor.notBefore(now)
            GuideUiState(
                loaded = true,
                tabs = place.tabs,
                tab = place.tab,
                rows = rows,
                cursor = shown.copy(row = cursor.row.coerceIn(0, maxOf(rows.lastIndex, 0))),
                nowMillis = now,
                download = download,
                query = place.query,
                reminders = reminders,
                days = daysFrom(now),
                day = dayOf(shown.timeMillis, now),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), GuideUiState())

    public fun open(tab: GuideTab) {
        chosenTab.value = tab
        cursor.update { it.copy(row = 0) }
    }

    /** False when focus may leave the grid that way. */
    public fun up(): Boolean = move { it.up() }

    public fun down(): Boolean = move { it.down(state.value.rows.size) }

    public fun right(): Boolean = move { it.right(programmes()) }

    public fun left(): Boolean = move { it.left(programmes(), clock.epochMillis()) }

    public fun refresh(): Unit = downloads.start(sources)

    /** Keeps the row, and the time of day. */
    public fun showDay(offset: Int) {
        val now = clock.epochMillis()
        val day = daysFrom(now).firstOrNull { it.offset == offset } ?: return
        cursor.update { it.jumpTo(day.atMillis) }
    }

    private fun daysFrom(now: Long): List<GuideDay> {
        val zone = zone()
        val here = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone)
        val last = now + RefreshGuide.KEPT_AHEAD_MILLIS
        return generateSequence(0) { it + 1 }
            .map { offset ->
                val at = if (offset == 0) now else sameTimeAfter(here, offset, zone)
                GuideDay(offset, at)
            }.takeWhile { it.atMillis < last }
            .toList()
    }

    private fun sameTimeAfter(
        here: LocalDateTime,
        days: Int,
        zone: TimeZone,
    ): Long {
        val there = LocalDateTime(here.date.plus(days, DateTimeUnit.DAY), here.time)
        return there.toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()
    }

    private fun dayOf(
        time: Long,
        now: Long,
    ): Int {
        val zone = zone()
        val today = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date
        return today.daysUntil(Instant.fromEpochMilliseconds(time).toLocalDateTime(zone).date)
    }

    /** For the selected programme, if it's still to come. */
    public fun toggleReminder() {
        val current = state.value
        val station = current.row?.station ?: return
        val programme = current.selected?.takeIf { current.selectedIsLater } ?: return
        viewModelScope.launch {
            val set = current.reminderOf(station, programme)
            if (set != null) {
                reminders.remove(set)
            } else {
                val reminder =
                    Reminder(
                        station.preferred.key,
                        station.name,
                        programme.title,
                        programme.startMillis,
                        programme.endMillis,
                    )
                reminders.add(reminder)
            }
        }
    }

    private fun programmes(): List<Programme> =
        state.value.row
            ?.programmes
            .orEmpty()

    private fun move(step: (GuideCursor) -> GuideCursor?): Boolean {
        val next = step(cursor.value.notBefore(clock.epochMillis())) ?: return false
        cursor.value = next
        return true
    }

    private fun placeOf(chosen: GuideTab?): Flow<Place> {
        val from = clock.epochMillis()
        val to = from + COVERED_MILLIS
        return observeStations(ChannelQuery.Favorites).flatMapLatest { favorites ->
            val covered = reader.covered(from, to)
            val own = favorites.filter { it.guideKey in covered }
            val tabs =
                listOf(GuideTab()).filter { own.isNotEmpty() } + reader.groups(from, to).map { GuideTab(it) }
            val tab = chosen?.takeIf { it in tabs } ?: tabs.firstOrNull()
            val group = tab?.group
            if (group == null) {
                flowOf(Place(tabs, tab, ChannelQuery.Favorites, own))
            } else {
                val query = ChannelQuery.WithGuide(group, from, to)
                observeStations(query).map { Place(tabs, tab, query, it) }
            }
        }
    }

    /**
     * Only the rows someone may soon see, since a country can have thousands, and only half a day either side of the
     * cursor's moment, since a guide holds three days.
     */
    private suspend fun rowsNear(
        stations: List<Station>,
        slice: Slice,
    ): List<GuideRow> {
        val start = slice.halfDay * HALF_DAY_MILLIS
        val from = maxOf(clock.epochMillis(), start - HALF_DAY_MILLIS)
        val near = ((slice.page - 1) * PAGE).coerceAtLeast(0) until (slice.page + 2) * PAGE
        val keys = stations.filterIndexed { index, _ -> index in near }.mapNotNull { it.guideKey }.toSet()
        val found = reader.programmes(keys, from, start + 2 * HALF_DAY_MILLIS)
        return stations.map { GuideRow(it, it.guideKey?.let(found::get).orEmpty()) }
    }

    private companion object {
        const val HOUR_MILLIS = 60L * 60 * 1000
        const val COVERED_MILLIS = 12 * HOUR_MILLIS
        const val HALF_DAY_MILLIS = 12 * HOUR_MILLIS
        const val PAGE = 30
        const val KEEP_MILLIS = 5_000L
    }
}
