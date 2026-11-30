package app.zapitch.domain.sports

import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel

/** Adds what each channel of a catalog shows, when its name says so. */
public class EventFinder(
    categories: List<CatalogCategory>,
    nowEpochMillis: Long,
) {
    private val categoryById = categories.associateBy { it.id }
    private val parser = EventParser(nowEpochMillis)

    public fun annotate(channel: CatalogChannel): CatalogChannel {
        val event =
            channel.categoryIds
                .mapNotNull { categoryById[it] }
                .firstNotNullOfOrNull { parser.parse(channel.name, it) }
        return channel.copy(event = event)
    }
}
