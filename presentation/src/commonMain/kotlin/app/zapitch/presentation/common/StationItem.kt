package app.zapitch.presentation.common

import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.Station

public data class StationItem(
    val station: Station,
    val favorite: Boolean,
    /** What it shows now, if the guide knows. */
    val now: Programme? = null,
)

internal fun List<Station>.marked(favorites: Set<ChannelKey>): List<StationItem> =
    map { station -> StationItem(station, favorites.any { it in station }) }
