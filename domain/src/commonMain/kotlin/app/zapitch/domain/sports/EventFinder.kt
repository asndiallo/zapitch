package app.zapitch.domain.sports

import app.zapitch.domain.catalog.Sections
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.Section

/** Adds what each channel of a catalog shows, when its name says so. */
public class EventFinder(
    categories: List<CatalogCategory>,
    nowEpochMillis: Long,
) {
    // Decided once per category rather than once per channel: catalogs have thousands of channels per category.
    private val sportsById =
        categories.filter { Sections.of(it.name) == Section.Sports }.associateBy { it.id }
    private val parser = EventParser(nowEpochMillis)

    public fun annotate(channel: CatalogChannel): CatalogChannel {
        val event =
            channel.categoryIds
                .mapNotNull { sportsById[it] }
                .firstNotNullOfOrNull { parser.parseSports(channel.name, it) }
        return channel.copy(event = event)
    }
}
