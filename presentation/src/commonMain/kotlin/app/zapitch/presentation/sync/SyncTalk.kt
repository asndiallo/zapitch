package app.zapitch.presentation.sync

import kotlinx.coroutines.flow.Flow

/**
 * What this device says to another to keep both the same, as text that holds logins and only ever travels encrypted.
 * One starts, then each replies to the other until a reply is [SyncReply.done].
 */
public interface SyncTalk {
    /** A higher number each time there may be something new to tell. */
    public fun changes(): Flow<Long>

    public suspend fun start(): String

    /** Takes in what the other device said. Null when it's damaged, or from a version this one doesn't understand. */
    public suspend fun reply(said: String): SyncReply?
}

/** [done] when neither device has anything more to tell. The one that started needn't send it then. */
public class SyncReply(
    public val text: String,
    public val done: Boolean,
)
