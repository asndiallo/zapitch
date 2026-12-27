package app.zapitch.presentation.player

import app.zapitch.presentation.common.StationItem

/** Channels one press away while watching: the favorites, or what was watched lately for someone with none. */
public data class ChannelStrip(
    val favorites: Boolean = true,
    val stations: List<StationItem> = emptyList(),
)
