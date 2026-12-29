package app.zapitch.domain.usecase

import app.zapitch.domain.model.LockedAction
import app.zapitch.domain.model.Profile

/** The one place that decides which actions need a PIN, so every screen follows the same rules. */
public object ProfileLock {
    /** Whose PIN [action] needs, or null when it may happen at once. */
    public fun pinNeeded(action: LockedAction): Profile? =
        when (action) {
            // A kids profile is free to enter: its PIN keeps children in, not out.
            is LockedAction.Enter -> action.profile.takeIf { it.hasPin && !it.kids }

            is LockedAction.Leave -> action.profile.takeIf { it.kids && it.hasPin }

            is LockedAction.OpenSettings -> action.profile.takeIf { it.kids && it.hasPin }

            is LockedAction.Remove -> action.profile.takeIf { it.hasPin }

            // Whoever is watching as a profile already got past its PIN.
            is LockedAction.Edit -> action.profile.takeIf { it.hasPin && it.id != action.from }
        }
}
