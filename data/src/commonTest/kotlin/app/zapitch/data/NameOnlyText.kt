package app.zapitch.data

import app.zapitch.data.sql.ProfileText
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.SharedId

/** Keeps a profile by its name and shared id: what else is written is the format's business. */
internal object NameOnlyText : ProfileText {
    override fun write(profile: CopiedProfile) = "${profile.name}/${profile.id?.value}"

    override fun read(text: String): CopiedProfile? {
        val parts = text.split('/').takeIf { it.size == 2 } ?: return null
        return CopiedProfile(
            name = parts[0],
            color = ProfileColor.Sky,
            pin = null,
            kids = false,
            channelView = ChannelView.List,
            sources = emptySet(),
            groups = emptyList(),
            favorites = emptyList(),
            recents = emptyList(),
            variants = emptyList(),
            id = SharedId(parts[1]),
        )
    }
}
