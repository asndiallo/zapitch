package app.zapitch.presentation.guide

import app.zapitch.domain.model.GuideDownload
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.usecase.RefreshGuide
import app.zapitch.presentation.common.OneAtATime
import app.zapitch.presentation.common.Operation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/** Guide downloads belong to the app, so leaving a screen doesn't throw the work away. */
public class GuideDownloads(
    private val refresh: RefreshGuide,
    private val settings: PlaybackSettingsStore,
    scope: CoroutineScope,
) {
    private val work = OneAtATime(scope)
    public val operation: StateFlow<Operation> = work.operation

    public fun start(sources: Set<SourceId>) {
        work.run { refresh.all(sources) }
    }

    /** For when nothing is playing, since a large download could disturb a stream. */
    public fun startIfDue(sources: Set<SourceId>) {
        if (isAutomatic) work.run { refresh.stale(sources) }
    }

    /** [startIfDue], after what's already running. */
    public suspend fun startWhenFree(sources: Set<SourceId>): Unit =
        work.runWhenFree({ isAutomatic && refresh.isDue(sources) }) { refresh.stale(sources) }

    private val isAutomatic get() = settings.settings.value.guideDownload == GuideDownload.Automatic
}
