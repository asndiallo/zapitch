package app.zapitch.domain.port

import kotlinx.coroutines.flow.StateFlow

/** Belong to the TV, like playback settings. */
public interface UpdatePreferences {
    /** Checks once a day on its own. On by default, so fixes reach people who never look for them. */
    public val automatic: StateFlow<Boolean>

    public fun setAutomatic(on: Boolean)

    public fun lastCheckMillis(): Long

    public fun checked(atMillis: Long)
}
