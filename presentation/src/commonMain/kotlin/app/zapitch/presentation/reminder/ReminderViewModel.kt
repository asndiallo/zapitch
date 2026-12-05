package app.zapitch.presentation.reminder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.ReminderStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * The reminder to show now: from shortly before its programme starts until it ends or someone answers it. One that
 * came due while the app was closed shows on opening, if its programme is still on.
 */
@OptIn(ExperimentalCoroutinesApi::class)
public class ReminderViewModel(
    private val store: ReminderStore,
    private val clock: Clock,
) : ViewModel() {
    public val due: StateFlow<Reminder?> =
        store
            .reminders()
            .flatMapLatest(::dueOf)
            .distinctUntilChanged()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), null)

    init {
        viewModelScope.launch { store.removeEnded(clock.epochMillis()) }
    }

    /** Wakes only when one comes due or ends, and then on time, rather than every minute. */
    private fun dueOf(all: List<Reminder>): Flow<Reminder?> =
        flow {
            while (true) {
                val now = clock.epochMillis()
                emit(all.firstOrNull { now >= it.startMillis - LEAD_MILLIS && now < it.endMillis })
                val next =
                    all
                        .flatMap { listOf(it.startMillis - LEAD_MILLIS, it.endMillis) }
                        .filter { it > now }
                        .minOrNull() ?: break
                delay((next - now).milliseconds)
            }
        }

    /** Watched or dismissed, it has done its job. */
    public fun answer(reminder: Reminder) {
        viewModelScope.launch { store.remove(reminder) }
    }

    public companion object {
        /** Long enough to finish what you're doing. */
        public const val LEAD_MILLIS: Long = 2L * 60 * 1000
        private const val KEEP_MILLIS = 5_000L
    }
}
