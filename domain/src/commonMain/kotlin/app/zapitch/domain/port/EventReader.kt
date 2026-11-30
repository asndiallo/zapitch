package app.zapitch.domain.port

import app.zapitch.domain.model.Broadcast
import kotlinx.coroutines.flow.Flow

/** The events on channels one profile can see. */
public fun interface EventReader {
    public fun broadcasts(): Flow<List<Broadcast>>
}
