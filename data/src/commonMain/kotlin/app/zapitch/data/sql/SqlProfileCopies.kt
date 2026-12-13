package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.CopiedFavorite
import app.zapitch.domain.model.CopiedGroup
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.CopiedRecent
import app.zapitch.domain.model.CopiedVariant
import app.zapitch.domain.model.HashedPin
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.ProfileCopies
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

public class SqlProfileCopies(
    private val db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : ProfileCopies {
    private val queries = db.profileQueries

    override suspend fun read(): List<CopiedProfile> =
        withContext(ioDispatcher) {
            db.transactionWithResult {
                queries
                    .profiles()
                    .executeAsList()
                    .groupBy { it.id }
                    .map { (id, rows) ->
                        val first = rows.first()
                        val pin = queries.pin(id).executeAsOne()
                        val hash = pin.pinHash
                        val salt = pin.pinSalt
                        CopiedProfile(
                            name = first.name,
                            color = ProfileColor.entries.firstOrNull { it.name == first.color } ?: ProfileColor.Lime,
                            pin = if (hash != null && salt != null) HashedPin(hash, salt) else null,
                            kids = first.kids != 0L,
                            channelView =
                                queries.channelView(id).executeAsOne().let { name ->
                                    ChannelView.entries.firstOrNull { it.name == name } ?: ChannelView.List
                                },
                            sources = rows.mapNotNull { row -> row.sourceId?.let(::SourceId) }.toSet(),
                            groups =
                                queries
                                    .copiedGroups(id) { source, name -> CopiedGroup(SourceId(source), name) }
                                    .executeAsList(),
                            favorites =
                                queries
                                    .copiedFavorites(id) { source, channel, position ->
                                        CopiedFavorite(ChannelKey(SourceId(source), channel), position)
                                    }.executeAsList(),
                            recents =
                                queries
                                    .copiedRecents(id) { source, channel, at ->
                                        CopiedRecent(ChannelKey(SourceId(source), channel), at)
                                    }.executeAsList(),
                            variants =
                                queries
                                    .copiedVariants(id) { source, channel, stem ->
                                        CopiedVariant(ChannelKey(SourceId(source), channel), stem)
                                    }.executeAsList(),
                        )
                    }
            }
        }

    override suspend fun replaceWith(profiles: List<CopiedProfile>): Unit =
        withContext(ioDispatcher) {
            db.transaction {
                queries
                    .profiles()
                    .executeAsList()
                    .map { it.id }
                    .distinct()
                    .forEach(db::deleteProfile)
                profiles.forEach(::add)
            }
        }

    private fun add(profile: CopiedProfile) {
        queries.insertProfile(profile.name, profile.color.name)
        val id = queries.lastInsertedId().executeAsOne()
        queries.setLock(pinHash = profile.pin?.hash, pinSalt = profile.pin?.salt, kids = profile.kids.toLong(), id = id)
        queries.setChannelView(profile.channelView.name, id)
        profile.sources.forEach { queries.addSource(id, it.value) }
        profile.groups.forEach { queries.selectGroup(id, it.source.value, it.name) }
        profile.favorites.forEach {
            queries.addCopiedFavorite(id, it.channel.source.value, it.channel.id, it.position)
        }
        profile.recents.forEach {
            queries.markWatched(id, it.channel.source.value, it.channel.id, it.watchedAtEpochMillis)
        }
        profile.variants.forEach {
            queries.chooseVariant(id, it.channel.source.value, it.stem, it.channel.id)
        }
    }

    private fun Boolean.toLong() = if (this) 1L else 0L
}
