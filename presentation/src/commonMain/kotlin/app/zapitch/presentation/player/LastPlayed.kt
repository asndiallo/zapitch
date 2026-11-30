package app.zapitch.presentation.player

import app.zapitch.domain.model.ChannelKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Shared between the player and the list it was opened from. */
public class LastPlayed {
    private val _channel = MutableStateFlow<ChannelKey?>(null)
    public val channel: StateFlow<ChannelKey?> = _channel.asStateFlow()

    internal fun set(key: ChannelKey) {
        _channel.value = key
    }
}
