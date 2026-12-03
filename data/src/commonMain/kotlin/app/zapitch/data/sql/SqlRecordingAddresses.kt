package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.port.RecordingAddresses
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

public class SqlRecordingAddresses(
    db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : RecordingAddresses {
    private val queries = db.catalogQueries

    override suspend fun of(channel: ChannelKey): String? =
        withContext(ioDispatcher) {
            queries.recordingAddress(channel.source.value, channel.id).executeAsOneOrNull()
        }
}
