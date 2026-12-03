package app.zapitch.data.sql

import app.zapitch.data.db.CatalogQueries
import app.zapitch.domain.model.SourceId

/** Must run inside a transaction. */
internal fun CatalogQueries.deleteCatalogOf(source: SourceId) {
    deleteEvents(source.value)
    deleteRecordingAddresses(source.value)
    deleteChannelCategories(source.value)
    deleteChannels(source.value)
    deleteCategories(source.value)
}
