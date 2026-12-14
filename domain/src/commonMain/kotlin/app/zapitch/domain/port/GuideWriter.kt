package app.zapitch.domain.port

import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.SourceId
import kotlinx.coroutines.flow.Flow

/** Replaces a guide bit by bit. The previous one stays until [finish], so a failed download loses nothing. */
public interface GuideWriter {
    /** When the guide was last replaced, or 0. */
    public suspend fun loadedAt(source: SourceId): Long

    /** Those to load again however new they are, each time that changes. */
    public fun toLoad(): Flow<Set<SourceId>>

    /** The guide ids that channels of [source] have. */
    public suspend fun wantedIds(source: SourceId): Set<String>

    /** Starts over, discarding what an earlier attempt left behind. */
    public suspend fun begin(source: SourceId)

    public fun add(
        source: SourceId,
        programmes: List<CatalogProgramme>,
    )

    public suspend fun finish(
        source: SourceId,
        atEpochMillis: Long,
    )
}
