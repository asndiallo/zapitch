package app.zapitch.domain.usecase

import app.zapitch.domain.catalog.TitleName
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.Suggestion
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.SimilarTitles
import app.zapitch.domain.port.TitleReader
import app.zapitch.domain.port.WatchStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** What to watch because of what was, without anything watched already. The provider isn't asked. */
public class SuggestTitles(
    private val watch: WatchStore,
    private val reader: TitleReader,
    private val similar: SimilarTitles,
    private val findSimilar: FindSimilarTitles,
    private val dispatcher: CoroutineDispatcher,
) {
    /** For movies and shows together. Again when something else has been watched, not each time a place is saved. */
    public fun fromHistory(): Flow<List<Suggestion>> =
        combine(
            watch.history().distinctUntilChanged { old, new -> outline(old) == outline(new) },
            reader.isComplete(TitleKind.Movie).distinctUntilChanged(),
            reader.isComplete(TitleKind.Show).distinctUntilChanged(),
        ) { history, _, _ -> history }
            .conflate()
            .map { suggest(it) { true } }
            .distinctUntilChanged()
            .flowOn(dispatcher)

    /** For one kind, in one language, country or service. */
    public suspend fun fromHistory(
        kind: TitleKind,
        group: String,
    ): List<Suggestion> =
        withContext(dispatcher) {
            val history = watch.history().first()
            suggest(history) { it.kind == kind && similar.groupOf(it) == group }
        }

    /** What to go on with once [key] is over. */
    public suspend fun after(key: TitleKey): List<Title> =
        withContext(dispatcher) { findSimilar.alike(key, names(watch.history().first())) }

    private suspend fun suggest(
        history: List<ContinueItem>,
        fits: suspend (TitleKey) -> Boolean,
    ): List<Suggestion> {
        val seen = names(history).toMutableSet()
        val found = ArrayList<Suggestion>()
        val tried = ArrayList<TitleName.Series>()
        for (item in history) {
            if (found.size == MAX_ROWS || tried.size == MAX_TRIED) break
            val key = item.playable.title
            // One row for a series, however many of it were watched.
            if (!watchedEnough(item) || tried.any { item.name in it } || !fits(key)) continue
            TitleName.series(item.name)?.let(tried::add)
            val titles = findSimilar.alike(key, seen)
            if (titles.size < FindSimilarTitles.FEW) continue
            found += Suggestion(key, item.name, titles)
            titles.mapTo(seen) { TitleName.key(it.name) }
        }
        return found
    }

    private fun outline(history: List<ContinueItem>) = history.map { it.playable.title to watchedEnough(it) }

    private fun names(history: List<ContinueItem>) = history.mapTo(HashSet()) { TitleName.key(it.name) }

    /** A movie tried for a few minutes says nothing. A show left at the start of an episode had one before it. */
    private fun watchedEnough(item: ContinueItem): Boolean =
        when (item.playable.title.kind) {
            TitleKind.Movie -> item.progress.fraction >= LIKED_FRACTION
            TitleKind.Show -> item.progress.started || item.progress.positionMillis == 0L
        }

    private companion object {
        const val LIKED_FRACTION = 0.2f

        /** More would push the rest far down. */
        const val MAX_ROWS = 2

        /** Someone's last few say enough, and each takes a moment to look up. */
        const val MAX_TRIED = 6
    }
}
