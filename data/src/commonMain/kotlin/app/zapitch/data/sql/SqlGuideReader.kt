package app.zapitch.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.zapitch.data.db.ZapitchDatabase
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

public class SqlGuideReader(
    db: ZapitchDatabase,
    private val profile: ProfileId,
    private val ioDispatcher: CoroutineDispatcher,
) : GuideReader,
    ProgrammeReader by SqlProgrammeReader(db, ioDispatcher) {
    private val queries = db.guideQueries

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

    override suspend fun search(
        text: String,
        fromMillis: Long,
        limit: Int,
    ): List<ProgrammeMatch> =
        if (text.isBlank()) {
            emptyList()
        } else {
            withContext(ioDispatcher) {
                queries
                    .searchProgrammes(profile.value, fromMillis, LikePattern.of(text), limit.toLong()) {
                        source,
                        channel,
                        start,
                        end,
                        title,
                        description,
                        ->
                        ProgrammeMatch(ChannelKey(SourceId(source), channel), Programme(title, description, start, end))
                    }.executeAsList()
            }
        }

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
}
