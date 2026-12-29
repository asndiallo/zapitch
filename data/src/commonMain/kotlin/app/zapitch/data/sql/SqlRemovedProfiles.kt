package app.zapitch.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.RemovedProfile
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.ProfileCopies
import app.zapitch.domain.port.RemovedProfiles
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

public class SqlRemovedProfiles(
    private val db: ZapitchDatabase,
    private val text: ProfileText,
    private val copies: ProfileCopies,
    private val ioDispatcher: CoroutineDispatcher,
) : RemovedProfiles {
    private val queries = db.removedQueries

    override fun all(): Flow<List<RemovedProfile>> =
        queries
            .removed { uid, name, color, at ->
                RemovedProfile(
                    SharedId(uid),
                    name,
                    ProfileColor.entries.firstOrNull { it.name == color } ?: ProfileColor.Lime,
                    at,
                )
            }.asFlow()
            .mapToList(ioDispatcher)

    override suspend fun bringBack(id: SharedId): Boolean {
        // Another device may have done it meanwhile, and what it has since is newer.
        if (all().first().none { it.id == id }) return true
        val profile = withContext(ioDispatcher) { text.read(written(id)) } ?: return false
        val here =
            withContext(ioDispatcher) { db.catalogQueries.sourceUids().executeAsList() }.map { SourceId(it.id) }.toSet()
        copies.restore(listOf(profile.only(here)))
        withContext(ioDispatcher) { queries.forget(id.value) }
        return true
    }

    private fun written(id: SharedId): String =
        buildString {
            do {
                val piece = queries.piece(length.toLong(), id.value).executeAsOneOrNull().orEmpty()
                append(piece)
            } while (piece.isNotEmpty())
        }

    override suspend fun forgetBefore(epochMillis: Long): Unit =
        withContext(ioDispatcher) { queries.forgetBefore(epochMillis) }

    /** A source removed since then has nothing here that its favorites could belong to. */
    private fun CopiedProfile.only(here: Set<SourceId>) =
        copy(
            sources = sources intersect here,
            groups = groups.filter { it.source in here },
            favorites = favorites.filter { it.channel.source in here },
            recents = recents.filter { it.channel.source in here },
            variants = variants.filter { it.channel.source in here },
            myList = myList.filter { it.title.key.source in here },
            watched = watched.filter { it.title.key.source in here },
            reminders = reminders.filter { it.channel.source in here },
        )
}

/** Removes a profile and keeps what it was, inside the transaction of whoever calls. */
internal fun ZapitchDatabase.removeProfile(
    id: Long,
    text: ProfileText,
) {
    val rows = ProfileRows(this)
    rows.parts()[id]?.let { parts ->
        val whole = rows.whole(id, parts)
        removedQueries.keep(requireNotNull(whole.id).value, whole.name, whole.color.name, text.write(whole))
    }
    deleteProfile(id)
}
