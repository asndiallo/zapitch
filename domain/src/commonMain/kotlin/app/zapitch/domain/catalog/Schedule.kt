package app.zapitch.domain.catalog

import app.zapitch.domain.model.Programme

public object Schedule {
    /** Guides list programmes that overlap. The one that starts later is more specific, so the earlier one is cut. */
    public fun tidy(programmes: List<Programme>): List<Programme> {
        val ordered = programmes.sortedBy { it.startMillis }.distinctBy { it.startMillis }
        return ordered.mapIndexed { index, it ->
            val nextStart = ordered.getOrNull(index + 1)?.startMillis ?: it.endMillis
            if (nextStart < it.endMillis) it.copy(endMillis = nextStart) else it
        }
    }
}
