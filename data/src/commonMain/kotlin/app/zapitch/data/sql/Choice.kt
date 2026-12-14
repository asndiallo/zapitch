package app.zapitch.data.sql

import app.zapitch.domain.model.CopiedFavorite
import app.zapitch.domain.model.CopiedGroup
import app.zapitch.domain.model.CopiedListed
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.CopiedRecent
import app.zapitch.domain.model.CopiedVariant
import app.zapitch.domain.model.CopiedWatch
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Sport

/** The episode number a movie is stored under. */
internal const val MOVIE = 0L

/** Which of a profile's choices, as the triggers in `Change.sq` note it. [source] is 0 when it isn't about one. */
internal data class ChoiceKey(
    val source: Long,
    val kind: String,
    val item: String,
)

/** Of two devices' that are as old as each other, the one with more [weight] stays. */
internal class Choice(
    val key: ChoiceKey,
    val add: () -> Unit,
    val weight: Long = 0,
    val remove: () -> Unit,
)

internal val SourceId.key get() = ChoiceKey(value, "profileSource", "")
internal val CopiedGroup.key get() = ChoiceKey(source.value, "selectedGroup", name)
internal val CopiedFavorite.key get() = ChoiceKey(channel.source.value, "favorite", "${channel.id}")
internal val CopiedRecent.key get() = ChoiceKey(channel.source.value, "recent", "${channel.id}")
internal val CopiedVariant.key get() = ChoiceKey(channel.source.value, "chosenVariant", stem)
internal val CopiedListed.key get() = with(title.key) { ChoiceKey(source.value, "myList", "${kind.name}/$id") }
internal val CopiedWatch.key
    get() = with(title.key) { ChoiceKey(source.value, "watch", "${kind.name}/$id/${episode ?: MOVIE}") }

/** The kind, title and episode of what [CopiedWatch.key] made, or null for any other. */
internal fun ChoiceKey.watched(): Triple<String, Long, Long>? {
    if (kind != "watch") return null
    val parts = item.split('/')
    val title = parts.getOrNull(1)?.toLongOrNull()
    val episode = parts.getOrNull(2)?.toLongOrNull()
    return if (title != null && episode != null) Triple(parts[0], title, episode) else null
}

internal val Sport.key get() = ChoiceKey(0, "followedSport", name)
internal val Reminder.key get() = ChoiceKey(channel.source.value, "reminder", "${channel.id}/$startMillis")

internal fun teamKey(team: String) = ChoiceKey(0, "followedTeam", team)

/** With only the choices that are [kept]. */
internal fun CopiedProfile.only(kept: Set<ChoiceKey>): CopiedProfile =
    copy(
        sources = sources.filter { it.key in kept }.toSet(),
        groups = groups.filter { it.key in kept },
        favorites = favorites.filter { it.key in kept },
        recents = recents.filter { it.key in kept },
        variants = variants.filter { it.key in kept },
        myList = myList.filter { it.key in kept },
        watched = watched.filter { it.key in kept },
        follows =
            Follows(
                follows.teams.filter { teamKey(it) in kept }.toSet(),
                follows.sports.filter { it.key in kept }.toSet(),
            ),
        reminders = reminders.filter { it.key in kept },
    )
