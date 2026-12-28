package app.zapitch.tv.navigation

import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.TitleCategory
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind

sealed interface Route {
    /** Where what it shows comes from, if that's one source: without it, there's nothing left to show. */
    val source: SourceId? get() = null

    /** The sidebar and the place it shows. */
    data object Shell : Route

    data object Groups : Route

    data object AddSource : Route

    data object Backup : Route

    data object Restore : Route

    data class EditSource(
        val id: SourceId,
    ) : Route

    /** A null [id] creates a profile. */
    data class EditProfile(
        val id: ProfileId?,
    ) : Route

    data class Fixture(
        val id: String,
    ) : Route

    data class TitlePage(
        val key: TitleKey,
    ) : Route {
        override val source get() = key.source
    }

    /** A null [category] looks in all of them. */
    data class TitleSearch(
        val kind: TitleKind,
        val category: TitleCategory?,
    ) : Route {
        override val source get() = category?.key?.source
    }

    data class Watch(
        val playable: PlayableKey,
        val fromBeginning: Boolean = false,
    ) : Route {
        override val source get() = playable.title.source
    }

    data class CatchUp(
        val name: String,
        val channel: Channel,
    ) : Route {
        override val source get() = channel.key.source
    }

    data class Recording(
        val channel: Channel,
        val programme: Programme,
    ) : Route {
        override val source get() = channel.key.source
    }

    /** It zaps between sources, so it follows the channel it has come to instead. */
    data class Player(
        val query: ChannelQuery,
        val channel: ChannelKey,
        /** Leaving it can keep the channel playing beside the lists it was opened from. */
        val fromLiveTv: Boolean = false,
    ) : Route
}
