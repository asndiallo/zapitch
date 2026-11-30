package app.zapitch.domain.usecase

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Lets large downloads take turns. Together they could need more memory than a TV gives an app. */
public class LargeWork {
    private val turn = Mutex()

    public suspend fun <T> run(block: suspend () -> T): T = turn.withLock { block() }
}
