package app.zapitch.presentation.guide

import app.zapitch.domain.model.GuideDownload
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.usecase.RefreshGuide
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.runOperation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Guide downloads belong to the app, so leaving a screen doesn't throw the work away. */
public class GuideDownloads(
    private val refresh: RefreshGuide,
    private val settings: PlaybackSettingsStore,
    private val scope: CoroutineScope,
) {
    private val _operation = MutableStateFlow<Operation>(Operation.Idle)
    public val operation: StateFlow<Operation> = _operation.asStateFlow()

    public fun start(sources: Set<SourceId>): Unit = run { refresh.all(sources) }

    /** For when nothing is playing, since a large download could disturb a stream. */
    public fun startIfDue(sources: Set<SourceId>) {
        if (settings.settings.value.guideDownload == GuideDownload.Automatic) run { refresh.stale(sources) }
    }

    private fun run(download: suspend () -> Unit) {
        val before = _operation.value
        if (before == Operation.Running || !_operation.compareAndSet(before, Operation.Running)) return
        scope.launch { runOperation({ _operation.value = it }) { download() } }
    }
}
