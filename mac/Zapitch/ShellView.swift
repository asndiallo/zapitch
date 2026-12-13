import SwiftUI
import ZapitchCore

/// The places beside their list, or the player in place of both.
struct ShellView: View {
    private static let checkedEvery = Duration.seconds(600)
    let container: AppleContainer
    let profile: Profile
    let switchProfile: (() -> Void)?
    let setUpFromTv: () -> Void
    @State private var place = Place.liveTv

    // Kept here, so leaving the player comes back to the same category and channel.
    @StateObject private var liveTv: Held<ChannelBrowserViewModel>
    @StateObject private var refresher: Refresher
    @State private var chosen: String?
    /// The channel playing, and the category it was chosen in, which the player zaps through.
    @State private var playing: (query: ChannelQuery, channel: ChannelKey)?

    init(
        container: AppleContainer, profile: Profile, switchProfile: (() -> Void)?, setUpFromTv: @escaping () -> Void
    ) {
        self.container = container
        self.profile = profile
        self.switchProfile = switchProfile
        self.setUpFromTv = setUpFromTv
        _refresher = StateObject(wrappedValue: Refresher(container: container, profile: profile))
        _liveTv = StateObject(wrappedValue: Held(container.liveTv(profile: profile)))
    }

    var body: some View {
        if let playing {
            PlayerView(container: container, profile: profile, query: playing.query, channel: playing.channel) {
                self.playing = nil
            }
        } else {
            NavigationSplitView {
                Sidebar(profile: profile, switchProfile: switchProfile, setUpFromTv: setUpFromTv, place: $place)
                    .navigationSplitViewColumnWidth(min: 170, ideal: 216, max: 280)
            } detail: {
                switch place {
                case .liveTv:
                    LiveTvView(model: liveTv.model, chosen: $chosen) { query, station in
                        playing = (query, station.preferred.key)
                    }
                }
            }
            // Only here, where nothing plays: a large download could disturb a stream.
            .task {
                // A Mac can leave the app open for days. After sleep, the next check comes at once.
                while !Task.isCancelled {
                    container.refreshIfDue(profile: profile)
                    try? await Task.sleep(for: Self.checkedEvery)
                }
            }
            .toolbar { RefreshButton(container: container, refresher: refresher) }
            .focusedSceneValue(\.refresher, refresher)
        }
    }
}
