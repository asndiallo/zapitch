package app.zapitch.domain.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What every player shows as a stream plays, and when it asks for the stream again after a failure: [policy] decides
 * how often and how long to wait. A player tells it what happened and does what it says.
 */
public class PlaybackRecovery(
    private val policy: ReconnectPolicy = ReconnectPolicy(),
) {
    private val _status = MutableStateFlow<PlaybackStatus>(PlaybackStatus.Loading)
    public val status: StateFlow<PlaybackStatus> = _status.asStateFlow()

    /** True while the next stream opened answers a reconnect. */
    private var reconnecting = false

    /** A stream is being opened. Unless it answers a reconnect, it starts with a full set of attempts. */
    public fun opening() {
        if (!reconnecting) {
            policy.reset()
            _status.value = PlaybackStatus.Loading
        }
        reconnecting = false
    }

    /** Nothing plays, for example while the next channel is found. */
    public fun stopped() {
        reconnecting = false
        _status.value = PlaybackStatus.Loading
    }

    public fun ready() {
        policy.reset()
        _status.value = PlaybackStatus.Playing
    }

    /** Waiting for more. While reconnecting, that's still what's shown. */
    public fun buffering() {
        if (policy.attempt == 0) _status.value = PlaybackStatus.Loading
    }

    /** How long to wait before asking for the stream again, or null when it has failed for good. */
    public fun failed(failure: PlaybackFailure): Long? {
        val delay = policy.next(failure)
        if (delay == null) {
            _status.value = PlaybackStatus.Failed(failure)
        } else {
            _status.value = PlaybackStatus.Reconnecting(policy.attempt)
            reconnecting = true
        }
        return delay
    }
}
