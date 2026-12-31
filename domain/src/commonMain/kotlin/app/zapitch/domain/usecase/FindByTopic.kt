package app.zapitch.domain.usecase

import app.zapitch.domain.catalog.TitleName
import app.zapitch.domain.catalog.Topic
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.TitleReader
import app.zapitch.domain.port.TopicSearch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Movies and shows of a genre or a kind of list, typed as "comedy" or "turkish drama", each title once. */
public class FindByTopic(
    private val reader: TitleReader,
    private val search: TopicSearch,
) {
    /** Nothing when [text] isn't one. Again once a whole list has been downloaded, not for each part of it. */
    public operator fun invoke(
        text: String,
        kinds: Set<TitleKind>,
        category: TitleCategoryKey? = null,
    ): Flow<List<Title>> {
        val topic = Topic.of(text) ?: return flowOf(emptyList())
        return combine(kinds.map(reader::isComplete)) { it.toList() }
            .distinctUntilChanged()
            .map {
                // More than are shown, as copies go.
                search.find(topic, kinds, category, MAX * 3).distinctBy { TitleName.key(it.name) }.take(MAX)
            }
    }

    private companion object {
        const val MAX = 40
    }
}
