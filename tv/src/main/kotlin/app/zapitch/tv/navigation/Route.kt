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

sealed interface Route {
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
    ) : Route

    data class TitleSearch(
        val category: TitleCategory,
    ) : Route

    data class Watch(
        val playable: PlayableKey,
        val fromBeginning: Boolean = false,
    ) : Route

    data class CatchUp(
        val name: String,
        val channel: Channel,
    ) : Route

    data class Recording(
        val channel: Channel,
        val programme: Programme,
    ) : Route

    data class Player(
        val query: ChannelQuery,
        val channel: ChannelKey,
    ) : Route
}
