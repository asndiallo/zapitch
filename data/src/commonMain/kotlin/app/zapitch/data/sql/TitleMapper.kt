package app.zapitch.data.sql

import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind

/** Matches the columns of the title table. */
internal fun titleOf(
    sourceId: Long,
    kind: String,
    id: Long,
    name: String,
    posterUrl: String?,
    year: Long?,
    rating: Double?,
    quality: String,
    extension: String,
) = Title(
    key = TitleKey(SourceId(sourceId), TitleKind.valueOf(kind), id),
    name = name,
    posterUrl = posterUrl,
    year = year?.toInt(),
    rating = rating,
    quality = quality,
    extension = extension,
)
