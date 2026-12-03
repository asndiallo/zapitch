package app.zapitch.domain.usecase

import app.zapitch.domain.model.AppRelease
import app.zapitch.domain.model.UpdateException
import app.zapitch.domain.model.VersionName
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.ReleaseSource
import app.zapitch.domain.port.UpdatePreferences

/** Finds a release newer than the one installed. */
public class CheckForUpdate(
    private val releases: ReleaseSource,
    private val preferences: UpdatePreferences,
    private val installed: VersionName?,
    private val clock: Clock,
) {
    /** When asked. Failures are the caller's to show. */
    public suspend fun now(): AppRelease? {
        val now = clock.epochMillis()
        val latest = releases.latest()
        preferences.checked(now)
        return latest?.takeIf { installed != null && it.version > installed }
    }

    /**
     * On its own, at most once a day, and never when the person turned it off. A failure waits for the next day too, so
     * a TV that's offline doesn't ask again each time Home opens.
     */
    public suspend fun ifDue(): AppRelease? {
        if (!preferences.automatic.value) return null
        val now = clock.epochMillis()
        if (now - preferences.lastCheckMillis() in 0 until INTERVAL_MILLIS) return null
        return try {
            now()
        } catch (_: UpdateException) {
            preferences.checked(now)
            null
        }
    }

    private companion object {
        const val INTERVAL_MILLIS = 24L * 60 * 60 * 1000
    }
}
