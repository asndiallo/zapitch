package app.zapitch.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.catalog.FoldedText
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.GuideKey
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProgrammeMatch
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.GuideReader
import app.zapitch.domain.port.ProgrammeReader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

public class SqlGuideReader internal constructor(
    db: ZapitchDatabase,
    private val profile: ProfileId,
    private val ioDispatcher: CoroutineDispatcher,
    private val manyMatches: Long,
) : GuideReader,
    ProgrammeReader by SqlProgrammeReader(db, ioDispatcher) {
    private val queries = db.guideQueries

    public constructor(db: ZapitchDatabase, profile: ProfileId, ioDispatcher: CoroutineDispatcher) :
        this(db, profile, ioDispatcher, MANY_MATCHES)

    /** Follows the small table, not the programmes, which change hundreds of times while a guide loads. */
    override fun changes(): Flow<Unit> =
        queries
            .guides()
            .asFlow()
            .mapToList(ioDispatcher)
            .distinctUntilChanged()
            .map {}

    override suspend fun groups(
        fromMillis: Long,
        toMillis: Long,
    ): List<String> =
        withContext(ioDispatcher) {
            queries.groupsWithGuide(profile.value, fromMillis, toMillis).executeAsList().distinct()
        }

    /**
     * Counts the matches first, since the quicker way to find them depends on how many there are: a few hundred are read
     * one by one, but a word in most titles is quicker found among the next hours of every channel.
     */
    override suspend fun search(
        text: String,
        fromMillis: Long,
        limit: Int,
    ): List<ProgrammeMatch> {
        if (text.isBlank()) return emptyList()
        val folded = FoldedText.of(text)
        val word = LikePattern.words(folded).maxBy { it.length }
        val pattern = LikePattern.of(folded)
        val max = limit.toLong()
        return withContext(ioDispatcher) {
            if (queries.countMatches(word, pattern, manyMatches).executeAsOne() < manyMatches) {
                queries.searchByTitle(profile.value, word, pattern, fromMillis, max, ::match).executeAsList()
            } else {
                fun soon(toMillis: Long) =
                    queries.searchSoon(profile.value, toMillis, fromMillis, word, pattern, max, ::match).executeAsList()
                // So many match that the next hours almost always have enough.
                soon(fromMillis + SOON_MILLIS).takeIf { it.size >= limit } ?: soon(Long.MAX_VALUE)
            }
        }
    }

    private fun match(
        source: Long,
        channel: Long,
        start: Long,
        end: Long,
        title: String,
        description: String?,
    ) = ProgrammeMatch(ChannelKey(SourceId(source), channel), Programme(title, description, start, end))

    override suspend fun covered(
        fromMillis: Long,
        toMillis: Long,
    ): Set<GuideKey> =
        withContext(ioDispatcher) {
            queries
                .covered(profile.value, fromMillis, toMillis) { source, id -> GuideKey(SourceId(source), id) }
                .executeAsList()
                .toSet()
        }

    private companion object {
        /**
         * Where reading matches one by one stops being quicker than reading the next hours of every channel: about
         * 20,000 on the emulator with a million programmes on 35,000 channels.
         */
        const val MANY_MATCHES = 20_000L
        const val SOON_MILLIS = 2 * 60 * 60 * 1000L
    }
}
