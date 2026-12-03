package app.zapitch.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.ReminderStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

public class SqlReminderStore(
    db: ZapitchDatabase,
    private val profile: ProfileId,
    private val ioDispatcher: CoroutineDispatcher,
) : ReminderStore {
    private val queries = db.profileQueries

    override fun reminders(): Flow<List<Reminder>> =
        queries
            .reminders(profile.value) { sourceId, channelId, startAt, endAt, title, channelName ->
                Reminder(ChannelKey(SourceId(sourceId), channelId), channelName, title, startAt, endAt)
            }.asFlow()
            .mapToList(ioDispatcher)

    override suspend fun add(reminder: Reminder): Unit =
        withContext(ioDispatcher) {
            with(reminder) {
                queries.addReminder(
                    profile.value,
                    channel.source.value,
                    channel.id,
                    startMillis,
                    endMillis,
                    title,
                    channelName,
                )
            }
        }

    override suspend fun remove(reminder: Reminder): Unit =
        withContext(ioDispatcher) {
            with(reminder) { queries.removeReminder(profile.value, channel.source.value, channel.id, startMillis) }
        }

    override suspend fun removeEnded(atMillis: Long): Unit =
        withContext(ioDispatcher) { queries.deleteEndedReminders(profile.value, atMillis) }
}
