package app.zapitch.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import app.zapitch.data.db.Watched
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.MyListOrder
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.WatchStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

public class SqlWatchStore(
    db: ZapitchDatabase,
    private val profile: ProfileId,
    private val ioDispatcher: CoroutineDispatcher,
) : WatchStore {
    private val queries = db.titleQueries
    private val profiles = db.profileQueries

    override fun continueWatching(): Flow<List<ContinueItem>> =
        history().map { items -> items.filter { !it.progress.finished }.take(MAX_SHOWN) }

    override fun history(): Flow<List<ContinueItem>> =
        queries
            .watched(profile.value, MAX_CONSIDERED)
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows ->
                rows
                    .map(::toItem)
                    // The newest episode of a show speaks for it, so a finished show doesn't offer an older one.
                    .distinctBy { it.playable.title }
            }

    override suspend fun forget(title: TitleKey) {
        withContext(ioDispatcher) {
            queries.forgetTitle(profile.value, title.source.value, title.kind.name, title.id)
        }
    }

    override suspend fun forgetEverything() {
        withContext(ioDispatcher) { queries.deleteWatchOfProfile(profile.value) }
    }

    override fun progressOf(title: TitleKey): Flow<Map<Long?, Progress>> =
        queries
            .watchOfTitle(profile.value, title.source.value, title.kind.name, title.id) { episode, position, duration ->
                episode.takeIf { it != MOVIE } to Progress(position, duration)
            }.asFlow()
            .mapToList(ioDispatcher)
            .map { it.toMap() }

    override suspend fun progress(playable: PlayableKey): Progress? =
        withContext(ioDispatcher) {
            val (source, kind, id) = playable.title
            queries
                .watchOf(profile.value, source.value, kind.name, id, playable.episode ?: MOVIE, ::Progress)
                .executeAsOneOrNull()
        }

    override suspend fun record(
        item: ContinueItem,
        atEpochMillis: Long,
    ) {
        withContext(ioDispatcher) {
            queries.recordWatch(
                profileId = profile.value,
                sourceId = item.playable.title.source.value,
                kind = item.playable.title.kind.name,
                titleId = item.playable.title.id,
                episodeId = item.playable.episode ?: MOVIE,
                name = item.name,
                posterUrl = item.posterUrl,
                season = item.season?.toLong(),
                number = item.number?.toLong(),
                position = item.progress.positionMillis,
                duration = item.progress.durationMillis,
                watchedAt = atEpochMillis,
            )
        }
    }

    override fun myList(
        kind: TitleKind?,
        order: MyListOrder,
    ): Flow<List<Title>> =
        queries
            .myListTitles(profile.value, kind?.name, order.name) {
                _,
                source,
                kind,
                id,
                name,
                poster,
                year,
                rating,
                quality,
                extension,
                _,
                ->
                titleOf(source, kind, id, name, poster, year, rating, quality, extension)
            }.asFlow()
            .mapToList(ioDispatcher)

    override fun myListOrder(): Flow<MyListOrder> =
        profiles
            .myListOrder(profile.value)
            .asFlow()
            .mapToOneOrNull(ioDispatcher)
            // A name this version doesn't know, from a newer one, keeps the usual order.
            .map { name -> MyListOrder.entries.firstOrNull { it.name == name } ?: MyListOrder.Added }

    override suspend fun setMyListOrder(order: MyListOrder): Unit =
        withContext(ioDispatcher) { profiles.setMyListOrder(order.name, profile.value) }

    override suspend fun setInMyList(
        title: Title,
        kept: Boolean,
        atEpochMillis: Long,
    ) {
        val (source, kind, id) = title.key
        withContext(ioDispatcher) {
            if (kept) {
                queries.addToMyList(
                    profileId = profile.value,
                    sourceId = source.value,
                    kind = kind.name,
                    titleId = id,
                    name = title.name,
                    posterUrl = title.posterUrl,
                    year = title.year?.toLong(),
                    rating = title.rating,
                    quality = title.quality,
                    extension = title.extension,
                    addedAt = atEpochMillis,
                )
            } else {
                queries.removeFromMyList(profile.value, source.value, kind.name, id)
            }
        }
    }

    private fun toItem(row: Watched) =
        ContinueItem(
            playable =
                PlayableKey(
                    TitleKey(SourceId(row.sourceId), TitleKind.valueOf(row.kind), row.titleId),
                    row.episodeId.takeIf { it != MOVIE },
                ),
            name = row.name,
            posterUrl = row.posterUrl,
            season = row.season?.toInt(),
            number = row.number?.toInt(),
            progress = Progress(row.position, row.duration),
            backdropUrl = row.backdropUrl,
            watchedAtEpochMillis = row.watchedAt,
        )

    private companion object {
        const val MOVIE = 0L
        const val MAX_CONSIDERED = 200L
        const val MAX_SHOWN = 20
    }
}
