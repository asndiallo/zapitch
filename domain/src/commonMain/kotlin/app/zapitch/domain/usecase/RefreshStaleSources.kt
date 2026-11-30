package app.zapitch.domain.usecase

import app.zapitch.domain.model.Profile
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.SourceStore
import kotlinx.coroutines.flow.first

/** Event channels are renamed all day, so old lists mislead. */
public class RefreshStaleSources(
    private val sources: SourceStore,
    private val refresh: RefreshSource,
    private val clock: Clock,
) {
    public suspend operator fun invoke(profile: Profile) {
        val oldest = clock.epochMillis() - MAX_AGE_MILLIS
        sources
            .sources()
            .first()
            .filter { it.id in profile.sources && it.refreshedAtEpochMillis < oldest }
            .forEach { refresh(it.id) }
    }

    private companion object {
        const val MAX_AGE_MILLIS = 6L * 60 * 60 * 1000
    }
}
