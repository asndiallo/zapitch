package app.zapitch.presentation.source

import app.zapitch.domain.model.SourceId
import app.zapitch.domain.usecase.RefreshSources
import app.zapitch.presentation.common.OneAtATime
import app.zapitch.presentation.common.Operation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Channel downloads belong to the app, so leaving a screen doesn't throw the work away. */
public class ChannelDownloads(
    private val refresh: RefreshSources,
    private val scope: CoroutineScope,
) {
    private val work = OneAtATime(scope)
    public val operation: StateFlow<Operation> = work.operation

    public fun start(sources: Set<SourceId>): Unit = work.run { refresh.all(sources) }

    /** For when nothing is playing, since a large download could disturb a stream. Without one due, nothing shows. */
    public fun startIfDue(sources: Set<SourceId>) {
        scope.launch {
            val due = refresh.due(sources)
            if (due.isNotEmpty()) start(due)
        }
    }
}
