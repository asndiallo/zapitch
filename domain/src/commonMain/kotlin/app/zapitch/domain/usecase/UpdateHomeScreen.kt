package app.zapitch.domain.usecase

import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.HomeScreenEntry
import app.zapitch.domain.model.LockedAction
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.port.HomeScreenRow
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.port.ProfileStore
import app.zapitch.domain.port.WatchStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/**
 * Puts what the person watching can go on with on the device's home screen. Anyone in the room sees that, before any
 * PIN, so a profile that needs one to enter shows nothing there.
 */
public class UpdateHomeScreen(
    private val row: HomeScreenRow,
    private val profiles: ProfileStore,
    private val settings: PlaybackSettingsStore,
    private val watchOf: (ProfileId) -> WatchStore,
) {
    /** For when the app is left. Goes on for a moment, as where the player stopped may still be being saved. */
    public suspend operator fun invoke(watching: ProfileId?) {
        val shown =
            profiles
                .profiles()
                .first()
                .filter {
                    settings.settings.value.homeScreenRow && ProfileLock.pinNeeded(
                        LockedAction.Enter(it),
                    ) == null
                }.map { it.id }
        when (watching) {
            // Nobody was chosen, so the row stays as the last person left it.
            null -> {
                row.entries().filter { it.link?.profile !in shown }.forEach { row.remove(it) }
            }

            in shown -> {
                withTimeoutOrNull(
                    SAVING,
                ) { watchOf(watching).continueWatching().collect { fill(watching, it) } }
            }

            else -> {
                row.entries().forEach { row.remove(it) }
            }
        }
    }

    private suspend fun fill(
        profile: ProfileId,
        items: List<ContinueItem>,
    ) {
        val there = row.entries()
        val kept = mutableSetOf<HomeScreenEntry>()
        items.filter { it.progress.started }.take(MAX_SHOWN).forEach { item ->
            val before = there.firstOrNull { it.isOf(profile, item) }
            // One that's as it was isn't written again, and one the person took off returns only once watched again.
            if (before == null ||
                before.watchedAtEpochMillis < item.watchedAtEpochMillis
            ) {
                row.put(profile, item, before)
            }
            if (before != null) kept += before
        }
        (there - kept)
            // Forgetting that it was taken off would bring it back.
            .filterNot { entry -> entry.dismissed && items.any { entry.isOf(profile, it) } }
            .forEach { row.remove(it) }
    }

    /** A show has one entry, whichever its episode. */
    private fun HomeScreenEntry.isOf(
        profile: ProfileId,
        item: ContinueItem,
    ) = link?.profile == profile && link.playable.title == item.playable.title

    private companion object {
        val SAVING = 5.seconds
        const val MAX_SHOWN = 10
    }
}
