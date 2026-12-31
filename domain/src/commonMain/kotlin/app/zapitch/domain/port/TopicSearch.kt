package app.zapitch.domain.port

import app.zapitch.domain.catalog.Topic
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKind

/** Finds what one profile can see by what it's about. Only what's been loaded: the provider isn't asked. */
public fun interface TopicSearch {
    /** Recent and well-known ones first, copies of one title included, in [category] alone when there is one. */
    public suspend fun find(
        topic: Topic,
        kinds: Set<TitleKind>,
        category: TitleCategoryKey?,
        max: Int,
    ): List<Title>
}
