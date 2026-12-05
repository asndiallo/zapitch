package app.zapitch.domain.port

import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.MyListOrder
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import kotlinx.coroutines.flow.Flow

/** One profile's place in movies and shows, and the titles it wants to keep. */
public interface WatchStore {
    /** Unfinished, newest first, one per show. */
    public fun continueWatching(): Flow<List<ContinueItem>>

    /** Everything watched, finished or not, newest first, one per show. */
    public fun history(): Flow<List<ContinueItem>>

    /** Forgets every episode of a show. */
    public suspend fun forget(title: TitleKey)

    public suspend fun forgetEverything()

    /** By episode id, or null for a movie. */
    public fun progressOf(title: TitleKey): Flow<Map<Long?, Progress>>

    public suspend fun progress(playable: PlayableKey): Progress?

    public suspend fun record(
        item: ContinueItem,
        atEpochMillis: Long,
    )

    /** Only [kind] when given. */
    public fun myList(
        kind: TitleKind? = null,
        order: MyListOrder = MyListOrder.Added,
    ): Flow<List<Title>>

    /** The order this profile chose for its list. */
    public fun myListOrder(): Flow<MyListOrder>

    public suspend fun setMyListOrder(order: MyListOrder)

    public suspend fun setInMyList(
        title: Title,
        kept: Boolean,
        atEpochMillis: Long,
    )
}
