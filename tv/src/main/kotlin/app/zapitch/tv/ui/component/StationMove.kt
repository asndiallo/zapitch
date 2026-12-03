package app.zapitch.tv.ui.component

import app.zapitch.domain.model.Station

/** Putting a list in order: OK picks a row up or puts it down, and up and down move the one that's picked. */
class StationMove(
    /** The id of the station being moved, if one is picked. */
    val picked: String?,
    val onPick: (Station?) -> Unit,
    val onMove: (station: Station, up: Boolean) -> Unit,
)
