package app.zapitch.presentation.search

import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.Station

/** A programme found by its title, on the station that shows it. */
public data class FoundProgramme(
    val station: Station,
    val programme: Programme,
    /** On when it was found, so OK plays it; otherwise OK sets a reminder. */
    val onNow: Boolean,
    val reminded: Boolean = false,
)
