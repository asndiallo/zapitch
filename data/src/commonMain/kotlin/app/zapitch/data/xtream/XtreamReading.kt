package app.zapitch.data.xtream

import app.zapitch.data.provider.CategoryGrouper
import app.zapitch.data.provider.providerJson
import app.zapitch.domain.model.CatalogCategory
import kotlinx.io.Source
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.io.decodeFromSource

/** Live channels, movies and shows all list their categories the same way. */
@OptIn(ExperimentalSerializationApi::class)
internal fun Source.readCategories(): List<CatalogCategory> =
    providerJson
        .decodeFromSource<List<CategoryDto>>(this)
        .filter { it.id.isNotEmpty() }
        .map { CatalogCategory(it.id, it.name.trim(), CategoryGrouper.groupOf(it.name)) }
