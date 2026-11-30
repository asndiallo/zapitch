package app.zapitch.domain.port

import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.ChannelKey
import kotlinx.coroutines.flow.Flow

/** One profile's favorites and history. */
public interface UserLibrary {
    public fun favorites(): Flow<Set<ChannelKey>>

    public suspend fun setFavorite(
        channel: ChannelKey,
        favorite: Boolean,
    )

    /** The qualities chosen by hand, at most one per station. */
    public fun chosenVariants(): Flow<Set<ChannelKey>>

    public suspend fun chooseVariant(channel: Channel)

    public suspend fun markWatched(
        channel: ChannelKey,
        atEpochMillis: Long,
    )

    public suspend fun forgetWatched(channels: Set<ChannelKey>)

    public suspend fun forgetEverythingWatched()
}
