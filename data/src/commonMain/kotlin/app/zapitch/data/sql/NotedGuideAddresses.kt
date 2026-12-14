package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.GuideAddresses
import kotlinx.coroutines.CoroutineDispatcher

/** [guides], noting when a source's change, which the database can't see. */
public class NotedGuideAddresses(
    private val guides: GuideAddresses,
    private val db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : GuideAddresses by guides {
    override suspend fun save(
        source: SourceId,
        addresses: List<String>,
    ) {
        guides.save(source, addresses)
        db.noteSource(source, ChangeKinds.GUIDES, ioDispatcher)
    }
}
