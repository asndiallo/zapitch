package app.zapitch.presentation.lock

import app.zapitch.domain.model.LockedAction
import app.zapitch.domain.model.Profile
import app.zapitch.domain.usecase.ProfileLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Does something at once, or once the right PIN is given. One question at a time. */
public class LockGate {
    private val _asking = MutableStateFlow<Profile?>(null)

    /** Whose PIN is being asked for. */
    public val asking: StateFlow<Profile?> = _asking.asStateFlow()

    private var then: (() -> Unit)? = null

    public fun run(
        action: LockedAction,
        block: () -> Unit,
    ) {
        val owner = ProfileLock.pinNeeded(action)
        if (owner == null) {
            block()
            return
        }
        then = block
        _asking.value = owner
    }

    public fun unlocked() {
        val block = then
        cancel()
        block?.invoke()
    }

    public fun cancel() {
        then = null
        _asking.value = null
    }
}
