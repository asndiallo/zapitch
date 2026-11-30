package app.zapitch.presentation.ondemand

import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.usecase.LoadTitles
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.runOperation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Downloads of full lists, which are large and take minutes. They belong to the app rather than a screen, so leaving
 * the screen doesn't throw the work away, and two screens can't start the same one.
 */
public class TitleDownloads(
    private val loadTitles: LoadTitles,
    private val scope: CoroutineScope,
) {
    private data class Download(
        val sources: Set<SourceId>,
        val kind: TitleKind,
    )

    private val operations = MutableStateFlow(emptyMap<Download, Operation>())

    public fun of(
        sources: Set<SourceId>,
        kind: TitleKind,
    ): Flow<Operation> = operations.map { it[Download(sources, kind)] ?: Operation.Idle }.distinctUntilChanged()

    public fun start(
        sources: Set<SourceId>,
        kind: TitleKind,
    ) {
        val download = Download(sources, kind)
        val before = operations.value
        if (before[download] == Operation.Running) return
        if (!operations.compareAndSet(before, before + (download to Operation.Running))) return start(sources, kind)
        scope.launch {
            runOperation({ step -> operations.update { it + (download to step) } }) {
                loadTitles.everything(sources, kind)
            }
        }
    }
}
