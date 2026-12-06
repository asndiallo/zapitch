package app.zapitch.tv

import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.GuideWriter

/** Adds up how long writing a guide takes, apart from reading and checking it, to tell which part a change slows. */
internal class TimedGuideWriter(
    private val writer: GuideWriter,
) : GuideWriter by writer {
    var addingNanos = 0L
        private set
    var finishingNanos = 0L
        private set

    override fun add(
        source: SourceId,
        programmes: List<CatalogProgramme>,
    ) {
        val started = System.nanoTime()
        writer.add(source, programmes)
        addingNanos += System.nanoTime() - started
    }

    override suspend fun finish(
        source: SourceId,
        atEpochMillis: Long,
    ) {
        val started = System.nanoTime()
        writer.finish(source, atEpochMillis)
        finishingNanos += System.nanoTime() - started
    }
}
