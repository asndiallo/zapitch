package app.zapitch.domain.usecase

import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Title

/** With this device's numbers for its sources. What belongs to a source that isn't in [ids] is left out. */
internal fun CopiedProfile.renumbered(ids: Map<SourceId, SourceId>): CopiedProfile {
    fun ChannelKey.renumbered() = ids[source]?.let { ChannelKey(it, id) }

    fun Title.renumbered() = ids[key.source]?.let { copy(key = key.copy(source = it)) }
    return copy(
        sources = sources.mapNotNull(ids::get).toSet(),
        groups = groups.mapNotNull { group -> ids[group.source]?.let { group.copy(source = it) } },
        favorites = favorites.mapNotNull { item -> item.channel.renumbered()?.let { item.copy(channel = it) } },
        recents = recents.mapNotNull { item -> item.channel.renumbered()?.let { item.copy(channel = it) } },
        variants = variants.mapNotNull { item -> item.channel.renumbered()?.let { item.copy(channel = it) } },
        myList = myList.mapNotNull { item -> item.title.renumbered()?.let { item.copy(title = it) } },
        watched = watched.mapNotNull { item -> item.title.renumbered()?.let { item.copy(title = it) } },
        reminders = reminders.mapNotNull { item -> item.channel.renumbered()?.let { item.copy(channel = it) } },
    )
}
