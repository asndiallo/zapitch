package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SharedNames
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.SharedSources
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

public class SqlSharedSources(
    private val db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : SharedSources {
    private val notes = SyncNotes(db)

    override suspend fun names(): Map<SourceId, SharedNames> =
        withContext(ioDispatcher) {
            db.transactionWithResult {
                db.catalogQueries
                    .sourceUids()
                    .executeAsList()
                    .associate { SourceId(it.id) to notes.names(SharedId(it.uid)) }
            }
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
}
