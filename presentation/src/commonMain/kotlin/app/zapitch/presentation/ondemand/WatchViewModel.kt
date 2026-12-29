package app.zapitch.presentation.ondemand

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.Season
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.OnDemandSource
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.port.TitleReader
import app.zapitch.domain.port.WatchStore
import app.zapitch.domain.usecase.GetTitleDetails
import app.zapitch.presentation.common.UiError
import app.zapitch.presentation.common.toUiError
import app.zapitch.presentation.player.StreamRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

public data class WatchUiState(
    val name: String = "",
    val episode: Episode? = null,
    val stream: StreamRequest? = null,
    val startAtMillis: Long = 0,
    val next: Episode? = null,
    val error: UiError? = null,
    /** Nothing left to play. */
    val finished: Boolean = false,
    /** Whether the next episode starts on its own. */
    val autoplay: Boolean = true,
    /** A show's seasons, to choose another episode from the player. Empty for a movie. */
    val seasons: List<Season> = emptyList(),
    /** How far each episode was watched, by episode id. */
    val progress: Map<Long?, Progress> = emptyMap(),
    /** A wide picture to show until the video does, if one is known. */
    val pictureUrl: String? = null,
    val title: Title? = null,
    /** What the title is about, if it's known. */
    val details: TitleDetails? = null,
)

/** Plays a movie or a show from where it was left, and goes on to the next episode. */
public class WatchViewModel(
    private val start: PlayableKey,
    private val fromBeginning: Boolean,
    private val reader: TitleReader,
    private val getDetails: GetTitleDetails,
    private val watch: WatchStore,
    private val vault: AccountVault,
    private val provider: OnDemandSource,
    private val clock: Clock,
    private val settings: PlaybackSettingsStore,
    /** Outlives this screen, so leaving it doesn't lose the place. */
    private val recordScope: CoroutineScope,
) : ViewModel() {
    private var title: Title? = null
    private var details: TitleDetails? = null
    private val seasons: List<Season> get() = details?.seasons.orEmpty()
    private var current = start
    private var requests = 0
    private var position: Progress? = null

    /** As in [position], but also for a title whose length isn't known, which has no progress to keep. */
    private var reachedMillis: Long? = null

    private val _state = MutableStateFlow(WatchUiState())
    public val state: StateFlow<WatchUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { reporting { begin() } }
        viewModelScope.launch { watch.progressOf(start.title).collect { p -> _state.update { it.copy(progress = p) } } }
    }

    /** Plays another episode of the show, from where it was left unless it was finished. */
    public fun play(episode: Episode) {
        position?.let { record(current, it) }
        val saved = _state.value.progress[episode.id]?.takeIf { it.started && !it.finished }
        play(episode, saved?.positionMillis ?: 0)
    }

    /** Called while playing, and when leaving, which changes nothing once it has ended. */
    public fun onProgress(
        positionMillis: Long,
        durationMillis: Long,
    ) {
        if (_state.value.finished) return
        reachedMillis = positionMillis
        if (durationMillis <= 0) return
        position = Progress(positionMillis, durationMillis)
        record(current, position ?: return)
    }

    public fun onEnded() {
        val last = position ?: Progress(1, 1)
        record(current, last.copy(positionMillis = last.durationMillis))
        val goesOn = settings.settings.value.autoplayNext && next()
        if (!goesOn) _state.update { it.copy(finished = true) }
    }

    /** False when there is no next episode. */
    public fun next(): Boolean {
        val episode = NextUp.after(seasons, current.episode) ?: return false
        play(episode, startAtMillis = 0)
        // Puts the show at its next episode even if it's left right away.
        record(current, Progress(0, 0))
        return true
    }

    /** Asks for a new URL, because a provider's links can expire, and goes on where playback was. */
    public fun reload() {
        val at = reachedMillis ?: _state.value.startAtMillis
        _state.update { it.copy(startAtMillis = at) }
        viewModelScope.launch { reporting { locate() } }
    }

    private suspend fun begin() {
        val found = reader.find(start.title) ?: throw ProviderException.UnexpectedResponse()
        title = found
        _state.update { it.copy(name = found.name) }
        val episode = if (start.title.kind == TitleKind.Show) openShow() else null
        if (start.title.kind == TitleKind.Movie) details = getDetails.known(start.title)
        val saved = watch.progress(start)?.takeIf { it.started && !it.finished && !fromBeginning }
        play(episode, saved?.positionMillis ?: 0)
    }

    /** Learns the show's episodes, and gives the one to start with. */
    private suspend fun openShow(): Episode? {
        fun TitleDetails.chosen() = seasons.flatMap { it.episodes }.firstOrNull { it.id == start.episode }
        var found = getDetails(start.title)
        // Newer than what was saved, such as one watched on another device.
        if (start.episode != null && found.chosen() == null) found = getDetails.load(start.title)
        details = found
        return found.chosen()
    }

    private fun play(
        episode: Episode?,
        startAtMillis: Long,
    ) {
        current = PlayableKey(start.title, episode?.id)
        position = null
        reachedMillis = null
        // Clearing the stream closes the old one, so two are never open at once.
        _state.update {
            WatchUiState(
                name = title?.name.orEmpty(),
                episode = episode,
                startAtMillis = startAtMillis,
                next = NextUp.after(seasons, episode?.id),
                autoplay = settings.settings.value.autoplayNext,
                seasons = seasons,
                progress = it.progress,
                pictureUrl = details?.backdropUrl,
                title = title,
                details = details,
            )
        }
        viewModelScope.launch { reporting { locate() } }
    }

    private suspend fun locate() {
        val account = vault.load(start.title.source) ?: throw ProviderException.InvalidLogin()
        val id = current.episode ?: start.title.id
        val extension = _state.value.episode?.extension ?: title?.extension.orEmpty()
        val location = provider.locate(account, start.title.kind, id, extension)
        _state.update { it.copy(stream = StreamRequest(++requests, location), error = null) }
    }

    private suspend fun reporting(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProviderException) {
            _state.update { it.copy(error = e.toUiError()) }
        }
    }

    private fun record(
        playable: PlayableKey,
        progress: Progress,
    ) {
        val shown = title ?: return
        val episode = _state.value.episode
        val item =
            ContinueItem(playable, shown.name, shown.posterUrl, episode?.season, episode?.number, progress)
        val now = clock.epochMillis()
        recordScope.launch { watch.record(item, now) }
    }
}
