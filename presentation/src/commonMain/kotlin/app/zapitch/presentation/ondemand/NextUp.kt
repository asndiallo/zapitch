package app.zapitch.presentation.ondemand

import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.Season

internal object NextUp {
    /** The furthest episode someone started, or the one after it once that's finished. */
    fun of(
        seasons: List<Season>,
        progress: Map<Long?, Progress>,
    ): Episode? {
        val all = seasons.flatMap { it.episodes }
        val furthest = all.indexOfLast { progress.containsKey(it.id) }
        if (furthest < 0) return all.firstOrNull()
        val finished = progress[all[furthest].id]?.finished == true
        return if (finished) all.getOrNull(furthest + 1) ?: all.first() else all[furthest]
    }

    fun after(
        seasons: List<Season>,
        episodeId: Long?,
    ): Episode? {
        val all = seasons.flatMap { it.episodes }
        val index = all.indexOfFirst { it.id == episodeId }
        return if (index < 0) null else all.getOrNull(index + 1)
    }
}
