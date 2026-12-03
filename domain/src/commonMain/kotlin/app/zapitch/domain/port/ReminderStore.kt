package app.zapitch.domain.port

import app.zapitch.domain.model.Reminder
import kotlinx.coroutines.flow.Flow

/** One profile's reminders, soonest first. */
public interface ReminderStore {
    public fun reminders(): Flow<List<Reminder>>

    public suspend fun add(reminder: Reminder)

    public suspend fun remove(reminder: Reminder)

    /** Forgets those that ended before [atMillis]. */
    public suspend fun removeEnded(atMillis: Long)
}
