package app.zapitch.core.player

import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.ProviderLag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Opens a stream again when it's refused just after our last one let go, as [ProviderLag] says, since the provider may
 * still be counting that one.
 */
internal class LagRetries(
    private val scope: CoroutineScope,
    private val time: TimeSource,
) {
    private var open: (() -> Unit)? = null
    private var waits: ArrayDeque<Long>? = null
    private var retry: Job? = null
    private var letGoAt: TimeMark? = null

    /** How long before the stream was opened our last one let go: a stream that fails also lets go, later. */
    private var openedSinceLetGo: Long? = null

    /** Has the player [open] a stream, now and at each retry. */
    fun open(open: () -> Unit) {
        forget()
        this.open = open
        open()
    }

    fun opening() {
        openedSinceLetGo = letGoAt?.elapsedNow()?.inWholeMilliseconds
    }

    fun letGo() {
        letGoAt = time.markNow()
    }

    /** Whether [failure] is dealt with here. */
    fun takes(failure: PlaybackFailure): Boolean {
        val again = open ?: return false
        val left = waits ?: ArrayDeque(ProviderLag.waitsAfter(failure, openedSinceLetGo)).also { waits = it }
        val wait = left.removeFirstOrNull()
        if (failure != PlaybackFailure.Refused || wait == null) return false
        retry =
            scope.launch {
                delay(wait)
                again()
            }
        return true
    }

    fun forget() {
        retry?.cancel()
        retry = null
        waits = null
        open = null
        openedSinceLetGo = null
    }
}
