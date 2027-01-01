package app.zapitch.data.sql

import app.cash.sqldelight.Query
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.catalog.Sections
import app.zapitch.domain.model.Category
import app.zapitch.domain.model.CategoryKey
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.CatalogReader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

public class SqlCatalogReader(
    db: ZapitchDatabase,
    private val profile: ProfileId,
    private val ioDispatcher: CoroutineDispatcher,
) : CatalogReader {
    private val queries = db.profileQueries
    private val catalogQueries = db.catalogQueries
    private val guideQueries = db.guideQueries
    private val near = NearChannels(db, profile)

    override fun visibleCategories(): Flow<List<Category>> =
        queries
            .visibleCategories(
                profile.value,
            ) { source, id, name, group -> Category(CategoryKey(SourceId(source), id), name, group, Sections.of(name)) }
            .asFlow()
            .mapToList(ioDispatcher)

    override fun channels(query: ChannelQuery): Flow<List<Channel>> =
        when (query) {
            is ChannelQuery.InCategory -> {
                queries.channelsInCategory(query.category.source.value, query.category.id, channelOf).asList()
            }

            is ChannelQuery.Search -> {
                search(query.text)
            }

            is ChannelQuery.Exactly -> {
                flow { emit(channelsByKey(query.channels)) }
            }

            // Once, since it would otherwise run again for every bit of a guide being loaded.
            is ChannelQuery.WithGuide -> {
                flow { emit(channelsWithGuide(query)) }
            }

            ChannelQuery.Favorites -> {
                queries.favoriteChannels(profile.value, channelOf).asList()
            }

            ChannelQuery.Recent -> {
                queries.recentChannels(profile.value, RECENT_LIMIT, channelOf).asList()
            }
        }

    private fun search(text: String): Flow<List<Channel>> =
        if (text.isBlank()) {
            flowOf(emptyList())
        } else {
            queries
                .searchChannels(profile.value, LikePattern.of(text), SEARCH_LIMIT.toLong(), channelOf)
                .asFlow()
                .map { query ->
                    withContext(ioDispatcher) {
                        val found = query.executeAsList()
                        if (found.size >= FEW) {
                            found
                        } else {
                            (found + near.find(text, FEW - found.size, SEARCH_LIMIT)).distinctBy { it.key }
                        }
                    }
                }
        }

    private suspend fun channelsWithGuide(query: ChannelQuery.WithGuide): List<Channel> =
        withContext(ioDispatcher) {
            guideQueries
                .channelsWithGuide(query.fromMillis, query.toMillis, profile.value, query.group, channelOf)
                .executeAsList()
        }

    private fun Query<Channel>.asList(): Flow<List<Channel>> = asFlow().mapToList(ioDispatcher)

    private suspend fun channelsByKey(keys: List<ChannelKey>): List<Channel> =
        withContext(ioDispatcher) {
            val found =
                keys
                    .groupBy({ it.source }, { it.id })
                    .flatMap { (source, ids) ->
                        ids.chunked(MAX_SQL_VARIABLES).flatMap {
                            catalogQueries.channelsByIds(source.value, it, channelOf).executeAsList()
                        }
                    }.associateBy { it.key }
            keys.mapNotNull { found[it] }
        }

    override suspend fun variantsOf(channels: List<Channel>): List<Channel> =
        withContext(ioDispatcher) {
            channels
                .groupBy({ it.key.source }, { it.variant?.stem })
                .flatMap { (source, stems) ->
                    stems.filterNotNull().distinct().chunked(MAX_SQL_VARIABLES).flatMap {
                        catalogQueries.channelsWithStems(source.value, it, channelOf).executeAsList()
                    }
                }
        }

    private companion object {
        const val SEARCH_LIMIT = 300

        /** With fewer than this, what's nearly the same is likely meant. */
        const val FEW = 5
        const val RECENT_LIMIT = 50L

        /** SQLite allows 999 in the versions some TVs have. */
        const val MAX_SQL_VARIABLES = 500
    }
}
