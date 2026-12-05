package app.zapitch.presentation.common

import app.zapitch.domain.port.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.time.Duration.Companion.milliseconds

private const val MINUTE_MILLIS = 60_000L

/** The time now, and again every minute, for things that change as time passes. */
internal fun minuteTicks(clock: Clock): Flow<Long> =
    flow {
        while (true) {
            emit(clock.epochMillis())
            delay(MINUTE_MILLIS.milliseconds)
        }
    }
