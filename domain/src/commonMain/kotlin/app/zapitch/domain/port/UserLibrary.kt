package app.zapitch.domain.port

import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelView
import kotlinx.coroutines.flow.Flow

/** One profile's favorites and history. */
public interface UserLibrary {
    public fun favorites(): Flow<Set<ChannelKey>>

    public suspend fun setFavorite(
        channel: ChannelKey,
        favorite: Boolean,
    )

    /**
     * Puts favorites in this order, which numbers them: one set of keys per station, all of its qualities. A new favorite
     * comes last.
     */
    public suspend fun orderFavorites(stations: List<Set<ChannelKey>>)

    /** The qualities chosen by hand, at most one per station. */
    public fun chosenVariants(): Flow<Set<ChannelKey>>

    public suspend fun chooseVariant(channel: Channel)

    public suspend fun markWatched(
        channel: ChannelKey,
        atEpochMillis: Long,
    )

    public suspend fun forgetWatched(channels: Set<ChannelKey>)

    public suspend fun forgetEverythingWatched()

    /** How this profile sees channels. */
    public fun channelView(): Flow<ChannelView>

    public suspend fun setChannelView(view: ChannelView)
}
