package app.zapitch.domain.port

import app.zapitch.domain.model.Category
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.ChannelQuery
import kotlinx.coroutines.flow.Flow

/** The channels one profile can see. */
public interface CatalogReader {
    public fun visibleCategories(): Flow<List<Category>>

    public fun channels(query: ChannelQuery): Flow<List<Channel>>

    /** Every channel that is a quality of the same station as one of [channels]. */
    public suspend fun variantsOf(channels: List<Channel>): List<Channel>
}
