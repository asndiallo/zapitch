package app.zapitch.domain.port

import app.zapitch.domain.model.Source
import app.zapitch.domain.model.SourceId
import kotlinx.coroutines.flow.Flow

public interface SourceStore {
    public fun sources(): Flow<List<Source>>

    public suspend fun create(name: String): SourceId

    public suspend fun rename(
        source: SourceId,
        name: String,
    )

    /** Also erases the source's channels and everything profiles saved about them. */
    public suspend fun remove(source: SourceId)
}
