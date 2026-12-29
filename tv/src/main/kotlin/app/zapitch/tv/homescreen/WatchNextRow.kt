package app.zapitch.tv.homescreen

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.media.tv.TvContract
import android.media.tv.TvContract.WatchNextPrograms
import android.net.Uri
import androidx.core.net.toUri
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.HomeScreenEntry
import app.zapitch.domain.model.HomeScreenLink
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.HomeScreenRow
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * The Play Next row of Android TV's home screen. Google TV's shows only Google's partners there, and ignores this. An
 * app sees its own entries alone.
 */
internal class WatchNextRow(
    private val context: Context,
    private val pictures: HomeScreenPictures,
    private val ioDispatcher: CoroutineDispatcher,
) : HomeScreenRow {
    private val resolver = context.contentResolver

    /** Some boxes come without what holds the row. */
    val exists: Boolean
        get() = resolver.acquireUnstableContentProviderClient(TvContract.AUTHORITY)?.use { true } ?: false

    override suspend fun entries(): List<HomeScreenEntry> = withContext(ioDispatcher) { read { it.toEntry() } }

    override suspend fun put(
        profile: ProfileId,
        item: ContinueItem,
        replacing: HomeScreenEntry?,
    ) {
        withContext(ioDispatcher) {
            if (!exists) return@withContext
            val link = HomeScreenLink(profile, item.playable)
            val values = values(link, item, picture(item, replacing))
            if (replacing != null && !replacing.dismissed) {
                resolver.update(address(replacing), values, null, null)
            } else {
                // The home screen never shows again an entry that was taken off, so it's made anew.
                if (replacing != null) resolver.delete(address(replacing), null, null)
                resolver.insert(WatchNextPrograms.CONTENT_URI, values)
            }
            dropUnusedPictures()
        }
    }

    override suspend fun remove(entry: HomeScreenEntry) {
        withContext(ioDispatcher) {
            resolver.delete(address(entry), null, null)
            dropUnusedPictures()
        }
    }

    private fun values(
        link: HomeScreenLink,
        item: ContinueItem,
        picture: Picture?,
    ) = ContentValues().apply {
        val movie = item.playable.title.kind == TitleKind.Movie
        put(
            WatchNextPrograms.COLUMN_TYPE,
            if (movie) WatchNextPrograms.TYPE_MOVIE else WatchNextPrograms.TYPE_TV_EPISODE,
        )
        put(WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE, WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
        put(WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS, item.watchedAtEpochMillis)
        put(WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS, item.progress.positionMillis.toInt())
        put(WatchNextPrograms.COLUMN_DURATION_MILLIS, item.progress.durationMillis.toInt())
        put(WatchNextPrograms.COLUMN_TITLE, item.name)
        put(WatchNextPrograms.COLUMN_SEASON_DISPLAY_NUMBER, item.season?.toString())
        put(WatchNextPrograms.COLUMN_EPISODE_DISPLAY_NUMBER, item.number?.toString())
        put(WatchNextPrograms.COLUMN_POSTER_ART_URI, picture?.uri?.toString())
        put(
            WatchNextPrograms.COLUMN_POSTER_ART_ASPECT_RATIO,
            if (picture?.wide == false) WatchNextPrograms.ASPECT_RATIO_2_3 else WatchNextPrograms.ASPECT_RATIO_16_9,
        )
        put(WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID, HomeScreenIntent.write(link))
        put(
            WatchNextPrograms.COLUMN_INTENT_URI,
            HomeScreenIntent.of(context, link).toUri(Intent.URI_INTENT_SCHEME),
        )
    }

    /** The one it has, unless a wide one can now take the place of a poster. */
    private suspend fun picture(
        item: ContinueItem,
        replacing: HomeScreenEntry?,
    ): Picture? {
        val before = replacing?.let { entry -> read { it.getLong(ID) to it.toPicture() }.toMap()[entry.id] }
        val wide = item.backdropUrl
        if (before != null && (before.wide || wide == null)) return before
        wide?.let { address -> pictures.keep(address, wide = true)?.let { return Picture(it, wide = true) } }
        if (before != null) return before
        return item.posterUrl?.let { pictures.keep(it, wide = false) }?.let { Picture(it, wide = false) }
    }

    private fun dropUnusedPictures() = pictures.dropAllBut(read { it.toPicture()?.uri }.filterNotNull())

    private fun address(entry: HomeScreenEntry): Uri =
        ContentUris.withAppendedId(WatchNextPrograms.CONTENT_URI, entry.id)

    private fun <T> read(row: (Cursor) -> T): List<T> =
        resolver
            .query(WatchNextPrograms.CONTENT_URI, columns, null, null, null)
            ?.use { cursor -> buildList { while (cursor.moveToNext()) add(row(cursor)) } }
            .orEmpty()

    private fun Cursor.toEntry() =
        HomeScreenEntry(
            id = getLong(ID),
            link = getString(LINK)?.let(HomeScreenIntent::parse),
            watchedAtEpochMillis = getLong(WATCHED_AT),
            dismissed = getInt(BROWSABLE) == 0,
        )

    private fun Cursor.toPicture() =
        getString(PICTURE)?.let { Picture(it.toUri(), getInt(ASPECT) != WatchNextPrograms.ASPECT_RATIO_2_3) }

    private class Picture(
        val uri: Uri,
        val wide: Boolean,
    )

    private companion object {
        val columns =
            arrayOf(
                WatchNextPrograms._ID,
                WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID,
                WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,
                WatchNextPrograms.COLUMN_BROWSABLE,
                WatchNextPrograms.COLUMN_POSTER_ART_URI,
                WatchNextPrograms.COLUMN_POSTER_ART_ASPECT_RATIO,
            )
        const val ID = 0
        const val LINK = 1
        const val WATCHED_AT = 2
        const val BROWSABLE = 3
        const val PICTURE = 4
        const val ASPECT = 5
    }
}
