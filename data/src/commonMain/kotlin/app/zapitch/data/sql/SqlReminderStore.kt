package app.zapitch.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.zapitch.data.db.ProfileQueries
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
    private val db: ZapitchDatabase,
    private val profile: ProfileId,
    private val ioDispatcher: CoroutineDispatcher,
) : ReminderStore {
    private val queries = db.profileQueries

    override fun reminders(): Flow<List<Reminder>> =
        queries
            .reminders(profile.value, ::reminderOf)
            .asFlow()
            .mapToList(ioDispatcher)

    override suspend fun add(reminder: Reminder): Unit =
        withContext(ioDispatcher) { queries.add(profile.value, reminder) }

    override suspend fun remove(reminder: Reminder): Unit =
        withContext(ioDispatcher) {
            with(reminder) { queries.removeReminder(profile.value, channel.source.value, channel.id, startMillis) }
        }

    override suspend fun removeEnded(atMillis: Long): Unit =
        withContext(ioDispatcher) { db.tidying { queries.deleteEndedReminders(profile.value, atMillis) } }
}

internal fun reminderOf(
    source: Long,
    channel: Long,
    startAt: Long,
    endAt: Long,
    title: String,
    channelName: String,
) = Reminder(ChannelKey(SourceId(source), channel), channelName, title, startAt, endAt)

internal fun ProfileQueries.add(
    profile: Long,
    reminder: Reminder,
) {
    with(reminder) {
        addReminder(profile, channel.source.value, channel.id, startMillis, endMillis, title, channelName)
    }
}
