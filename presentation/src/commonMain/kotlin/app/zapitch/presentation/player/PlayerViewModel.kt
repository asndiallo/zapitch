package app.zapitch.presentation.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.Station
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.port.StreamLocator
import app.zapitch.domain.port.UserLibrary
import app.zapitch.domain.usecase.ObserveStations
import app.zapitch.domain.usecase.ToggleFavorite
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.common.marked
import app.zapitch.presentation.common.toUiError
import app.zapitch.presentation.guide.GuideNow
import app.zapitch.presentation.guide.NowNext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

public class PlayerViewModel(
    query: ChannelQuery,
    private val firstChannel: ChannelKey,
    private val observeStations: ObserveStations,
    private val library: UserLibrary,
    private val vault: AccountVault,
    private val locator: StreamLocator,
    private val settings: PlaybackSettingsStore,
    private val lastPlayed: LastPlayed,
    private val clock: Clock,
    private val toggleFavorite: ToggleFavorite,
    guide: GuideNow,
) : ViewModel() {
    private val stations = MutableStateFlow<List<Station>>(emptyList())
    private var queue: List<Station>
        get() = stations.value
        set(value) {
            stations.value = value
        }
    private var index = 0

    /** Where the last channel was, in the list it was in, so going back and zapping on from there stay in that list. */
    private var last: Position? = null
    private var channel: Channel? = null
    private var favorites: Set<ChannelKey> = emptySet()

    /** The favorites in their order, which numbers them. */
    private val allFavorites = MutableStateFlow<List<Station>?>(null)
    private val numbered: List<Station> get() = allFavorites.value.orEmpty()
    private val failed = mutableSetOf<ChannelKey>()
    private var requests = 0
    private var locateJob: Job? = null

    /** Qualities picked since this player opened. The queue is a snapshot, so it doesn't know them. */
    private val picked = mutableMapOf<String, Channel>()

    private val _state =
        MutableStateFlow(
            settings.settings.value.let { PlayerUiState(buffering = it.buffering, livePause = it.livePause) },
        )
    public val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    /**
     * The list being zapped through, with what's on. Cold: the guide is only read while someone looks at it, and the
     * stations are the ones the player already holds.
     */
    public val channels: Flow<List<StationItem>> =
        guide.fill(
            combine(stations, library.favorites()) { all, keys -> all.marked(keys) },
            { it },
        ) { _, items -> items }

    /**
     * What the controls offer to switch to. Cold like [channels], and its recent channels are a snapshot too, since
     * watching one would move it to the front.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    public val strip: Flow<ChannelStrip> =
        guide.fill(
            allFavorites.filterNotNull().mapLatest { favorites ->
                if (favorites.isEmpty()) {
                    val recent = observeStations(ChannelQuery.Recent).first().take(MAX_RECENT)
                    ChannelStrip(favorites = false, recent.map { StationItem(it, favorite = false) })
                } else {
                    ChannelStrip(stations = favorites.map { StationItem(it, favorite = true) })
                }
            },
            { it.stations },
        ) { strip, stations -> strip.copy(stations = stations) }

    init {
        viewModelScope.launch {
            // A snapshot: watching reorders "Recent", which must not shuffle the queue mid-zap.
            queue = observeStations(query).first()
            index = queue.indexOfFirst { firstChannel in it }.coerceAtLeast(0)
            last = lastWatched()
            showStation()
        }
        showGuide(guide)
        viewModelScope.launch {
            observeStations(ChannelQuery.Favorites).collect { stations ->
                allFavorites.value = stations
                _state.update { it.copy(number = numberOf(it.station), favoriteCount = stations.size) }
            }
        }
        viewModelScope.launch {
            library.favorites().collect { keys ->
                favorites = keys
                _state.update { it.copy(favorite = isFavorite(it.station)) }
            }
        }
    }

    /** Nothing is shown rather than what the previous channel shows. */
    private fun showGuide(guide: GuideNow) {
        viewModelScope.launch {
            _state.map { it.station }.distinctUntilChanged().collectLatest { station ->
                _state.update { it.copy(guide = NowNext()) }
                if (station != null) guide.of(station).collect { found -> _state.update { it.copy(guide = found) } }
            }
        }
    }

    public fun next(): Unit = zap(1)

    /** Goes back to the channel watched before, and the list it was in. Pressed again, it comes back. */
    public fun backToLast() {
        val target = last ?: return
        last = Position(queue, index)
        queue = target.queue
        index = target.index
        showStation()
    }

    public fun previous(): Unit = zap(-1)

    /**
     * Plays the favorite with this number, and goes on zapping through the favorites from there. False when there's no
     * such favorite.
     */
    public fun tune(number: Int): Boolean {
        if (numbered.getOrNull(number - 1) == null) return false
        if (queue.getOrNull(index)?.id == numbered[number - 1].id) return true
        last = Position(queue, index)
        queue = numbered
        index = number - 1
        showStation()
        return true
    }

    public fun chooseQuality(choice: Channel) {
        val station = queue.getOrNull(index) ?: return
        if (choice.key == channel?.key || choice !in station.variants) return
        picked[station.id] = choice
        viewModelScope.launch { library.chooseVariant(choice) }
        failed.clear()
        play(choice)
    }

    public fun toggleFavorite() {
        queue.getOrNull(index)?.let(::toggleFavorite)
    }

    public fun toggleFavorite(station: Station) {
        viewModelScope.launch { toggleFavorite.invoke(station) }
    }

    /** Plays a channel found elsewhere, and goes on zapping through the [found] it was among. */
    public fun choose(
        station: Station,
        found: List<Station>,
    ) {
        val position = found.indexOfFirst { it.id == station.id }
        if (position < 0 || station.id == queue.getOrNull(index)?.id) return
        last = Position(queue, index).takeIf { queue.isNotEmpty() }
        queue = found
        index = position
        showStation()
    }

    /** Plays a channel picked from [channels]. */
    public fun choose(station: Station) {
        val found = queue.indexOfFirst { it.id == station.id }
        if (found >= 0 && found != index) moveTo(found)
    }

    /** Asks for a new URL, because a provider's links can expire. */
    public fun reload() {
        val current = channel ?: return
        locateJob?.cancel()
        locateJob =
            viewModelScope.launch {
                try {
                    val account = vault.load(current.key.source) ?: throw ProviderException.InvalidLogin()
                    val location = locator.locate(account, current.stream, settings.settings.value.format)
                    _state.update { it.copy(stream = StreamRequest(++requests, location), error = null) }
                } catch (e: ProviderException) {
                    _state.update { it.copy(error = e.toUiError()) }
                }
            }
    }

    /**
     * Moves on to a quality that hasn't failed yet. Not after a refusal, which usually means the connection limit, so
     * other qualities would be refused too.
     */
    public fun onFailed(failure: PlaybackFailure) {
        val current = channel ?: return
        failed += current.key
        if (failure == PlaybackFailure.Refused) return
        val alternative = queue[index].variants.firstOrNull { it.key !in failed } ?: return
        play(alternative)
    }

    private fun zap(step: Int) {
        if (queue.size < 2) return
        moveTo((index + step).mod(queue.size))
    }

    private fun moveTo(position: Int) {
        last = Position(queue, index)
        index = position
        showStation()
    }

    /** On opening, the newest other channel in Recent, so going back works across lists and visits. */
    private suspend fun lastWatched(): Position? {
        val current = queue.getOrNull(index) ?: return null
        val recent = observeStations(ChannelQuery.Recent).first()
        val found = recent.indexOfFirst { it.id != current.id }
        return if (found < 0) null else Position(recent, found)
    }

    private class Position(
        val queue: List<Station>,
        val index: Int,
    ) {
        val station: Station get() = queue[index]
    }

    private fun numberOf(station: Station?): Int? =
        station?.let { playing -> numbered.indexOfFirst { it.id == playing.id }.takeIf { it >= 0 }?.plus(1) }

    private fun isFavorite(station: Station?) = station != null && station.variants.any { it.key in favorites }

    private fun showStation() {
        val station = queue.getOrNull(index) ?: return
        failed.clear()
        play(picked[station.id] ?: station.preferred)
    }

    private fun play(target: Channel) {
        channel = target
        // Clearing the stream stops the old one, so two are never open at once.
        _state.update {
            it.copy(
                station = queue[index],
                channel = target,
                favorite = isFavorite(queue[index]),
                last = last?.station,
                number = numberOf(queue[index]),
                stream = null,
                error = null,
            )
        }
        lastPlayed.set(target.key)
        viewModelScope.launch { library.markWatched(target.key, clock.epochMillis()) }
        reload()
    }

    private companion object {
        const val MAX_RECENT = 20
    }
}
