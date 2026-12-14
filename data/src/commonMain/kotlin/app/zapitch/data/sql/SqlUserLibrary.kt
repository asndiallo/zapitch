package app.zapitch.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.UserLibrary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

public class SqlUserLibrary(
    private val db: ZapitchDatabase,
    private val profile: ProfileId,
    private val ioDispatcher: CoroutineDispatcher,
) : UserLibrary {
    private val queries = db.profileQueries

    override fun favorites(): Flow<Set<ChannelKey>> =
        queries
            .favorites(profile.value) { source, channel -> ChannelKey(SourceId(source), channel) }
            .asFlow()
            .mapToList(ioDispatcher)
            .map { it.toSet() }

    override suspend fun setFavorite(
        channel: ChannelKey,
        favorite: Boolean,
    ) {
        withContext(ioDispatcher) {
            if (favorite) {
                queries.addFavorite(profile.value, channel.source.value, channel.id)
            } else {
                queries.removeFavorite(profile.value, channel.source.value, channel.id)
            }
        }
    }

    override suspend fun orderFavorites(stations: List<Set<ChannelKey>>) {
        withContext(ioDispatcher) {
            queries.transaction {
                stations.forEachIndexed { position, keys ->
                    keys.forEach { queries.placeFavorite(position.toLong() + 1, profile.value, it.source.value, it.id) }
                }
            }
        }
    }

    override fun chosenVariants(): Flow<Set<ChannelKey>> =
        queries
            .chosenVariants(profile.value) { source, channel -> ChannelKey(SourceId(source), channel) }
            .asFlow()
            .mapToList(ioDispatcher)
            .map { it.toSet() }

    override suspend fun chooseVariant(channel: Channel) {
        val stem = channel.variant?.stem ?: return
        withContext(ioDispatcher) {
            queries.chooseVariant(profile.value, channel.key.source.value, stem, channel.key.id)
        }
    }

    override suspend fun markWatched(
        channel: ChannelKey,
        atEpochMillis: Long,
    ) {
        withContext(ioDispatcher) {
            queries.transaction {
                queries.markWatched(profile.value, channel.source.value, channel.id, atEpochMillis)
                db.tidying { queries.keepNewestWatched(profile.value, MAX_WATCHED) }
            }
        }
    }

    override suspend fun forgetWatched(channels: Set<ChannelKey>) {
        withContext(ioDispatcher) {
            queries.transaction {
                channels.forEach { queries.forgetWatched(profile.value, it.source.value, it.id) }
            }
        }
    }

    override suspend fun forgetEverythingWatched() {
        withContext(ioDispatcher) { queries.deleteRecentsOfProfile(profile.value) }
    }

    internal companion object {
        /** More than is ever shown, so it can't grow forever. */
        const val MAX_WATCHED = 200L
    }

    override fun channelView(): Flow<ChannelView> =
        queries
            .channelView(profile.value)
            .asFlow()
            .mapToOneOrNull(ioDispatcher)
            // A name this version doesn't know, from a newer one, keeps the list.
            .map { name -> ChannelView.entries.firstOrNull { it.name == name } ?: ChannelView.List }

    override suspend fun setChannelView(view: ChannelView): Unit =
        withContext(ioDispatcher) { queries.setChannelView(view.name, profile.value) }
}
