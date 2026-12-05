package app.zapitch.presentation.sleep

import app.zapitch.domain.port.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/** What the timer is set to. */
public enum class SleepChoice { Off, Minutes30, Minutes60, Minutes90, Minutes120, EndOfPlaying }

public data class SleepState(
    val choice: SleepChoice = SleepChoice.Off,
    /** When playback stops, if it's set. */
    val endsAtMillis: Long? = null,
    /** In the last minute, so the person can keep watching. */
    val warning: Boolean = false,
)

/** Stops playback after a while. It belongs to the app, so changing channel or title keeps it. */
public class SleepTimer(
    private val clock: Clock,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(SleepState())
    public val state: StateFlow<SleepState> = _state.asStateFlow()
    private val _expired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Once per timer, when it runs out. */
    public val expired: SharedFlow<Unit> = _expired.asSharedFlow()
    private var countdown: Job? = null

    /**
     * Moves to the next choice, as one button does each time it's pressed. [playingEndsAtMillis] is when what's playing
     * ends, if that's known; without it, "end of what's playing" is skipped.
     */
    public fun next(playingEndsAtMillis: Long?) {
        val now = clock.epochMillis()
        val canEnd = playingEndsAtMillis != null && playingEndsAtMillis > now
        var choice = SleepChoice.entries[(_state.value.choice.ordinal + 1) % SleepChoice.entries.size]
        if (choice == SleepChoice.EndOfPlaying && !canEnd) choice = SleepChoice.Off
        val endsAt =
            when (choice) {
                SleepChoice.Off -> null
                SleepChoice.EndOfPlaying -> playingEndsAtMillis
                else -> now + choice.minutes * MINUTE_MILLIS
            }
        set(choice, endsAt)
    }

    public fun cancel(): Unit = set(SleepChoice.Off, null)

    private fun set(
        choice: SleepChoice,
        endsAt: Long?,
    ) {
        countdown?.cancel()
        _state.value = SleepState(choice, endsAt)
        if (endsAt == null) return
        countdown =
            scope.launch {
                delay((endsAt - WARNING_MILLIS - clock.epochMillis()).milliseconds)
                _state.value = _state.value.copy(warning = true)
                delay((endsAt - clock.epochMillis()).milliseconds)
                _state.value = SleepState()
                _expired.emit(Unit)
            }
    }

    private val SleepChoice.minutes: Long
        get() =
            when (this) {
                SleepChoice.Minutes30 -> 30
                SleepChoice.Minutes60 -> 60
                SleepChoice.Minutes90 -> 90
                SleepChoice.Minutes120 -> 120
                else -> 0
            }

    private companion object {
        const val MINUTE_MILLIS = 60_000L
        const val WARNING_MILLIS = MINUTE_MILLIS
    }
}
