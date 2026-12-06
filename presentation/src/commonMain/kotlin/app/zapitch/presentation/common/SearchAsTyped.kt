package app.zapitch.presentation.common

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.transformLatest
import kotlin.time.Duration.Companion.milliseconds

/** Long enough between letters typed with a remote that a search runs once per word, not per letter. */
private val TYPING_PAUSE = 250.milliseconds

/**
 * What's found for each query as it's typed. New words show at once that a search is running, with nothing found yet,
 * so what the last words found never stands for the new ones; the search itself waits for typing to pause.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <Q, R> Flow<Q>.searchAsTyped(
    isBlank: (Q) -> Boolean,
    empty: (Q) -> R,
    searching: (Q) -> R,
    search: (Q) -> Flow<R>,
): Flow<R> =
    transformLatest { query ->
        if (isBlank(query)) {
            emit(empty(query))
        } else {
            emit(searching(query))
            delay(TYPING_PAUSE)
            emitAll(search(query))
        }
    }
