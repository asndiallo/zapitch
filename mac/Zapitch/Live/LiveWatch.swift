import Combine
import ZapitchCore

/// The live channel that plays, full size or beside the lists of Live TV. It's kept above both, so the picture goes from
/// one to the other on the same connection, and there's never a second.
@MainActor
final class LiveWatch: ObservableObject {
    @Published private(set) var session: LivePlayerSession?
    @Published private(set) var isFull = false
    /// The place the channel was opened from.
    private(set) var origin = Place.liveTv
    private let start: (ChannelQuery, ChannelKey) -> LivePlayerSession

    init(container: AppleContainer, profile: Profile) {
        start = { LivePlayerSession(container: container, profile: profile, query: $0, channel: $1) }
    }

    /// Plays [station] full size. The one that plays already only grows.
    func play(_ station: Station, from query: ChannelQuery, origin: Place) {
        self.origin = origin
        if session?.model.state.value.station?.id != station.id {
            // Its connection is closed before the next is asked for.
            let muted = session?.player.muted ?? false
            session?.end()
            session = start(query, station.preferred.key)
            session?.player.muted = muted
        }
        isFull = true
    }

    /// Leaves the full size, for the lists it was opened from if it's to play on there.
    func leave() {
        let keeps = session?.settings.playback.value.whileBrowsing != .off
        if origin == .liveTv, keeps { isFull = false } else { stop() }
    }

    func grow() { isFull = session != nil }

    func stop() {
        session?.end()
        session = nil
        isFull = false
    }

    /// Another device can remove a source while this plays it, and its login must not be used after that.
    func follow(_ profile: Profile) {
        if let channel = session?.model.state.value.channel, !profile.has(source: channel.key.source) { stop() }
    }
}
