package app.zapitch.domain.port

import app.zapitch.domain.model.ChannelKey

/** Each channel's recording address, kept apart from channel lists, which would otherwise carry thousands unused. */
public fun interface RecordingAddresses {
    /** Null if the provider gave none for this channel. */
    public suspend fun of(channel: ChannelKey): String?
}
