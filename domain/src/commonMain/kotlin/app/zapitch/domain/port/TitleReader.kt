package app.zapitch.domain.port

import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategory
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import kotlinx.coroutines.flow.Flow

/** The movies and shows one profile can see, as far as they've been loaded. */
public interface TitleReader {
    public fun categories(kind: TitleKind): Flow<List<TitleCategory>>

    public fun titles(category: TitleCategoryKey): Flow<List<Title>>

    /** The first [max] of [titles], as they are now. */
    public suspend fun first(
        category: TitleCategoryKey,
        max: Int,
    ): List<Title>

    /** Whatever the case, accents and marks. When few have the words typed, those nearly the same follow. */
    public fun search(
        text: String,
        kinds: Set<TitleKind>,
    ): Flow<List<Title>>

    /** The same in one category, with the words in any order. */
    public fun search(
        text: String,
        category: TitleCategoryKey,
    ): Flow<List<Title>>

    public suspend fun find(key: TitleKey): Title?

    /** True once everything of a kind has been loaded, rather than only opened categories. */
    public fun isComplete(kind: TitleKind): Flow<Boolean>

    /** Movies and shows together, newest first, of those downloaded so far. */
    public fun newest(max: Int): Flow<List<Title>>

    /** The newest of one language, country or service, of those downloaded so far. */
    public suspend fun newestIn(
        kind: TitleKind,
        group: String,
        max: Int,
    ): List<Title>
}
