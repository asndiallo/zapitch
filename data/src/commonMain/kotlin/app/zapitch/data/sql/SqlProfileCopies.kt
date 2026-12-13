package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.CopiedFavorite
import app.zapitch.domain.model.CopiedGroup
import app.zapitch.domain.model.CopiedListed
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.CopiedRecent
import app.zapitch.domain.model.CopiedVariant
import app.zapitch.domain.model.CopiedWatch
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.HashedPin
import app.zapitch.domain.model.MyListOrder
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.Title
import app.zapitch.domain.port.ProfileCopies
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

public class SqlProfileCopies(
    private val db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : ProfileCopies {
    private val queries = db.profileQueries
    private val titles = db.titleQueries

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
                            id = SharedId(queries.uid(id).executeAsOne()),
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
                            myList = myList(id),
                            myListOrder =
                                queries.myListOrder(id).executeAsOne().let { name ->
                                    MyListOrder.entries.firstOrNull { it.name == name } ?: MyListOrder.Added
                                },
                            watched = watched(id),
                            follows = follows(id),
                            reminders = queries.reminders(id, ::reminderOf).executeAsList(),
                        )
                    }
            }
        }

    private fun follows(profile: Long): Follows {
        val sports = queries.followedSports(profile).executeAsList()
        return Follows(
            teams = queries.followedTeams(profile).executeAsList().toSet(),
            sports = Sport.entries.filter { it.name in sports }.toSet(),
        )
    }

    private fun myList(profile: Long): List<CopiedListed> =
        titles
            .copiedMyList(profile) { source, kind, id, name, poster, year, rating, quality, extension, addedAt ->
                CopiedListed(titleOf(source, kind, id, name, poster, year, rating, quality, extension), addedAt)
            }.executeAsList()

    private fun watched(profile: Long): List<CopiedWatch> =
        titles.copiedWatch(profile, MAX_WATCHED).executeAsList().map { row ->
            CopiedWatch(
                title =
                    titleOf(
                        row.sourceId,
                        row.kind,
                        row.titleId,
                        row.name,
                        row.posterUrl,
                        row.year,
                        row.rating,
                        row.quality.orEmpty(),
                        row.extension.orEmpty(),
                    ),
                episode = row.episodeId.takeIf { it != MOVIE },
                season = row.season?.toInt(),
                number = row.number?.toInt(),
                progress = Progress(row.position, row.duration),
                watchedAtEpochMillis = row.watchedAt,
            )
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

    override suspend fun ids(): Map<ProfileId, SharedId> =
        withContext(ioDispatcher) {
            queries
                .profileUids { id, uid -> ProfileId(id) to SharedId(uid) }
                .executeAsList()
                .toMap()
        }

    override suspend fun restore(profiles: List<CopiedProfile>): Unit =
        withContext(ioDispatcher) {
            db.transaction {
                for (profile in profiles) {
                    val here = profile.id?.let { queries.profileWithUid(it.value).executeAsOneOrNull() }
                    if (here == null) add(profile) else replace(here, profile)
                }
            }
        }

    private fun add(profile: CopiedProfile) {
        queries.insertProfile(profile.name, profile.color.name, profile.id?.value)
        val id = queries.lastInsertedId().executeAsOne()
        lock(id, profile)
        fill(id, profile)
    }

    /** In its place, so whoever is watching with it stays there, and other devices see what changed in it. */
    private fun replace(
        id: Long,
        profile: CopiedProfile,
    ) {
        db.deleteChoices(id)
        queries.updateProfile(name = profile.name, color = profile.color.name, id = id)
        if (queries.pin(id).executeAsOne().pinHash == null) lock(id, profile)
        fill(id, profile)
    }

    private fun lock(
        id: Long,
        profile: CopiedProfile,
    ) = queries.setLock(pinHash = profile.pin?.hash, pinSalt = profile.pin?.salt, kids = profile.kids.toLong(), id = id)

    private fun fill(
        id: Long,
        profile: CopiedProfile,
    ) {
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
        queries.setMyListOrder(profile.myListOrder.name, id)
        profile.myList.forEach { add(id, it) }
        profile.watched.forEach { add(id, it) }
        profile.follows.teams.forEach { queries.followTeam(id, it) }
        profile.follows.sports.forEach { queries.followSport(id, it.name) }
        profile.reminders.forEach { queries.add(id, it) }
    }

    private fun add(
        profile: Long,
        listed: CopiedListed,
    ) {
        val title = listed.title
        add(title)
        titles.addToMyList(
            profileId = profile,
            sourceId = title.key.source.value,
            kind = title.key.kind.name,
            titleId = title.key.id,
            name = title.name,
            posterUrl = title.posterUrl,
            year = title.year?.toLong(),
            rating = title.rating,
            quality = title.quality,
            extension = title.extension,
            addedAt = listed.addedAtEpochMillis,
        )
    }

    private fun add(
        profile: Long,
        watch: CopiedWatch,
    ) {
        val title = watch.title
        add(title)
        titles.recordWatch(
            profileId = profile,
            sourceId = title.key.source.value,
            kind = title.key.kind.name,
            titleId = title.key.id,
            episodeId = watch.episode ?: MOVIE,
            name = title.name,
            posterUrl = title.posterUrl,
            season = watch.season?.toLong(),
            number = watch.number?.toLong(),
            position = watch.progress.positionMillis,
            duration = watch.progress.durationMillis,
            watchedAt = watch.watchedAtEpochMillis,
        )
    }

    private fun add(title: Title) {
        titles.addCopiedTitle(
            title.key.source.value,
            title.key.kind.name,
            title.key.id,
            title.name,
            title.posterUrl,
            title.year?.toLong(),
            title.rating,
            title.quality,
            title.extension,
        )
    }

    private fun Boolean.toLong() = if (this) 1L else 0L

    private companion object {
        /** The episode number a movie is stored under. */
        const val MOVIE = 0L

        /** Under 1 MB of a copy for each profile, as the other device reads no more than 8 MB in all. */
        const val MAX_WATCHED = 2_000L
    }
}
