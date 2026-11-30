package app.zapitch.domain.port

import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.SourceId

public interface CatalogWriter {
    /** Replaces one source's channels atomically, keeping every profile's choices. */
    public suspend fun replace(
        source: SourceId,
        categories: List<CatalogCategory>,
        channels: List<CatalogChannel>,
        atEpochMillis: Long,
    )
}
