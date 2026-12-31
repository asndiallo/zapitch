package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.catalog.SearchText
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
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.Title

/** Reads whole profiles and writes the parts of one, inside the transaction of whoever calls. */
internal class ProfileRows(
    private val db: ZapitchDatabase,
) {
    private val queries = db.profileQueries
    private val titles = db.titleQueries

    /** By this device's numbers. */
    fun all(): Map<Long, CopiedProfile> = parts().mapValues { (id, profile) -> whole(id, profile) }

    /** Without what they chose, which is most of it. */
    fun parts(): Map<Long, CopiedProfile> =
        queries
            .profiles()
            .executeAsList()
            .groupBy { it.id }
            .mapValues { (id, rows) ->
                val first = rows.first()
                val pin = queries.pin(id).executeAsOne()
                val hash = pin.pinHash
                val salt = pin.pinSalt
                val view = queries.channelView(id).executeAsOne()
                val order = queries.myListOrder(id).executeAsOne()
                emptyProfile(
                    first.name,
                    ProfileColor.entries.firstOrNull { it.name == first.color } ?: ProfileColor.Lime,
                ).copy(
                    id = SharedId(queries.uid(id).executeAsOne()),
                    pin = if (hash != null && salt != null) HashedPin(hash, salt) else null,
                    kids = first.kids != 0L,
                    channelView = ChannelView.entries.firstOrNull { it.name == view } ?: ChannelView.List,
                    myListOrder = MyListOrder.entries.firstOrNull { it.name == order } ?: MyListOrder.Added,
                    sources = rows.mapNotNull { row -> row.sourceId?.let(::SourceId) }.toSet(),
                )
            }

    /** [parts], with all that profile [id] chose. */
    fun whole(
        id: Long,
        parts: CopiedProfile,
    ): CopiedProfile =
        parts.copy(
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
            watched = watched(id),
            follows = follows(id),
            reminders = queries.reminders(id, ::reminderOf).executeAsList(),
        )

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

    fun lock(
        id: Long,
        profile: CopiedProfile,
    ) {
        queries.setLock(pinHash = profile.pin?.hash, pinSalt = profile.pin?.salt, kids = profile.kids.toLong(), id = id)
    }

    /** Everything it chose, each with how to add it to profile [id] or remove it from there. */
    fun choices(
        id: Long,
        profile: CopiedProfile,
    ): List<Choice> =
        buildList {
            profile.sources.mapTo(this) { source ->
                Choice(source.key, { queries.addSource(id, source.value) }) { queries.removeSource(id, source.value) }
            }
            profile.groups.mapTo(this) {
                val source = it.source.value
                Choice(
                    it.key,
                    { queries.selectGroup(id, source, it.name) },
                ) { queries.deselectGroup(id, source, it.name) }
            }
            profile.favorites.mapTo(this) { favorite(id, it) }
            profile.recents.mapTo(this) {
                val (source, channel) = it.channel
                val at = it.watchedAtEpochMillis
                Choice(it.key, { queries.markWatched(id, source.value, channel, at) }, at) {
                    queries.forgetWatched(id, source.value, channel)
                }
            }
            profile.variants.mapTo(this) {
                val (source, channel) = it.channel
                Choice(it.key, { queries.chooseVariant(id, source.value, it.stem, channel) }, -channel) {
                    queries.removeVariant(id, source.value, it.stem)
                }
            }
            profile.myList.mapTo(this) { listed(id, it) }
            profile.watched.mapTo(this) { watch(id, it) }
            profile.follows.teams.mapTo(this) { team ->
                Choice(teamKey(team), { queries.followTeam(id, team) }) { queries.unfollowTeam(id, team) }
            }
            profile.follows.sports.mapTo(this) { sport ->
                Choice(sport.key, { queries.followSport(id, sport.name) }) { queries.unfollowSport(id, sport.name) }
            }
            profile.reminders.mapTo(this) {
                val (source, channel) = it.channel
                Choice(it.key, { queries.add(id, it) }) {
                    queries.removeReminder(id, source.value, channel, it.startMillis)
                }
            }
        }

    private fun favorite(
        profile: Long,
        favorite: CopiedFavorite,
    ): Choice {
        val (source, channel) = favorite.channel
        val place = favorite.position
        return Choice(
            favorite.key,
            add = {
                queries.addCopiedFavorite(profile, source.value, channel, place)
                // When it's one already, in another place.
                queries.placeFavorite(place, profile, source.value, channel)
            },
            weight = -place,
        ) { queries.removeFavorite(profile, source.value, channel) }
    }

    private fun listed(
        profile: Long,
        listed: CopiedListed,
    ): Choice {
        val title = listed.title
        val (source, kind, id) = title.key
        val add: () -> Unit = {
            add(title)
            titles.addToMyList(
                profileId = profile,
                sourceId = source.value,
                kind = kind.name,
                titleId = id,
                name = title.name,
                posterUrl = title.posterUrl,
                year = title.year?.toLong(),
                rating = title.rating,
                quality = title.quality,
                extension = title.extension,
                addedAt = listed.addedAtEpochMillis,
            )
        }
        return Choice(listed.key, add, -listed.addedAtEpochMillis) {
            titles.removeFromMyList(profile, source.value, kind.name, id)
        }
    }

    private fun watch(
        profile: Long,
        watch: CopiedWatch,
    ): Choice {
        val title = watch.title
        val (source, kind, id) = title.key
        val episode = watch.episode ?: MOVIE
        val add: () -> Unit = {
            add(title)
            titles.recordWatch(
                profileId = profile,
                sourceId = source.value,
                kind = kind.name,
                titleId = id,
                episodeId = episode,
                name = title.name,
                posterUrl = title.posterUrl,
                season = watch.season?.toLong(),
                number = watch.number?.toLong(),
                position = watch.progress.positionMillis,
                duration = watch.progress.durationMillis,
                watchedAt = watch.watchedAtEpochMillis,
            )
        }
        return Choice(watch.key, add, watch.watchedAtEpochMillis) {
            titles.forgetWatch(profile, source.value, kind.name, id, episode)
        }
    }

    /** For one that [whole] leaves out, when [key] is of one. */
    fun forgetOldWatch(
        profile: Long,
        key: ChoiceKey,
    ) {
        val (kind, title, episode) = key.watched() ?: return
        titles.forgetWatch(profile, key.source, kind, title, episode)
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
            SearchText.of(title.name),
        )
    }

    private fun Boolean.toLong() = if (this) 1L else 0L

    private companion object {
        /** Under 1 MB of a backup for each profile, as no more than 8 MB of one is read. */
        const val MAX_WATCHED = 2_000L
    }
}

internal fun emptyProfile(
    name: String,
    color: ProfileColor,
) = CopiedProfile(
    name = name,
    color = color,
    pin = null,
    kids = false,
    channelView = ChannelView.List,
    sources = emptySet(),
    groups = emptyList(),
    favorites = emptyList(),
    recents = emptyList(),
    variants = emptyList(),
)
