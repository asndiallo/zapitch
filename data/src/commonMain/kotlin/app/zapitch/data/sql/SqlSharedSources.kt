package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.SharedSources
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

public class SqlSharedSources(
    private val db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : SharedSources {
    override suspend fun ids(): Map<SourceId, SharedId> =
        withContext(ioDispatcher) {
            db.catalogQueries
                .sourceUids { id, uid -> SourceId(id) to SharedId(uid) }
                .executeAsList()
                .toMap()
        }

    override suspend fun adopt(ids: Map<SourceId, SharedId>): Unit =
        withContext(ioDispatcher) {
            db.transaction {
                ids.forEach { (source, shared) ->
                    val made = db.catalogQueries.sourceUid(source.value).executeAsOne()
                    db.catalogQueries.setSourceUid(shared.value, source.value)
                    db.changeQueries.forgetUid("source", made)
                    db.changeQueries.note(0, 0, "source", shared.value, deleted = 0)
                }
            }
        }

    override suspend fun startOver(ids: Map<SourceId, SharedId>): Unit =
        withContext(ioDispatcher) {
            db.transaction {
                ids.forEach { (source, shared) -> db.catalogQueries.setSourceUid(shared.value, source.value) }
                db.changeQueries.forgetAll()
                // Other devices haven't heard of any of this, nor this one of what they did since.
                db.changeQueries.renameLog()
                db.changeQueries.forgetHeard()
            }
        }
}
