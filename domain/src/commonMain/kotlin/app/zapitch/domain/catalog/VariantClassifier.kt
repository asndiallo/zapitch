package app.zapitch.domain.catalog

import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.Variant

/**
 * Decides which channels are the same station. A missed match only leaves a duplicate, while a wrong one hides a
 * channel, so it's strict: same country, and the same name apart from quality.
 */
public class VariantClassifier(
    categories: List<CatalogCategory>,
) {
    private val categoryById = categories.associateBy { it.id }

    // Decided once per category rather than once per channel.
    private val eventCategoryIds = categories.filter { isEvent(it.name) }.mapTo(HashSet()) { it.id }

    public fun classify(channel: CatalogChannel): CatalogChannel = channel.copy(variant = variantOf(channel))

    private fun variantOf(channel: CatalogChannel): Variant? {
        if (channel.categoryIds.any { it in eventCategoryIds } || isEvent(channel.name)) return null
        val parsed = QualityParser.parse(channel.name)
        if (parsed.stem.count(Char::isLetterOrDigit) < 2) return null
        val group =
            channel.categoryIds
                .firstNotNullOfOrNull { categoryById[it] }
                ?.group
                .orEmpty()
        return Variant("$group/${parsed.stem}", parsed.label, parsed.rank)
    }

    /** Event channels differ by what's on, and their numbers are often the only difference. */
    private fun isEvent(name: String): Boolean = event.containsMatchIn(name)

    private companion object {
        val event =
            Regex(
                "\\bvs?\\b| @ |\\d{1,2}:\\d{2}|\\d{4}-\\d\\d-\\d\\d|\\d\\s?[ap]m\\b|\\bexclusive\\b|\\bppv\\b|ᴾᴾⱽ|\\bevents?\\b",
                RegexOption.IGNORE_CASE,
            )
    }
}
