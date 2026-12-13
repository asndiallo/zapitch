import SwiftUI
import ZapitchCore

/// The places beside their list, or the player in place of both.
struct ShellView: View {
    private static let checkedEvery = Duration.seconds(600)
    let container: AppleContainer
    let profile: Profile
    let switchProfile: (() -> Void)?
    let setUpFromTv: () -> Void
    let backups: BackupActions?
    @State private var place = Place.home

    // Kept here, so leaving the player comes back to the same category and channel.
    @StateObject private var home: HomePlace
    @StateObject private var liveTv: LivePlace
    @StateObject private var refresher: Refresher
    @StateObject private var movies: TitlePlace
    @StateObject private var shows: TitlePlace
    @StateObject private var library: LibraryPlace
    @State private var playing: Playing?

    private enum Playing {
        /// With the list it was chosen in, which the player zaps through.
        case channel(ChannelKey, ChannelQuery)
        case title(Watching)
    }

    init(
        container: AppleContainer, profile: Profile, switchProfile: (() -> Void)?, setUpFromTv: @escaping () -> Void,
        backups: BackupActions?
    ) {
        self.container = container
        self.profile = profile
        self.switchProfile = switchProfile
        self.setUpFromTv = setUpFromTv
        self.backups = backups
        _refresher = StateObject(wrappedValue: Refresher(container: container, profile: profile))
        _home = StateObject(wrappedValue: HomePlace(container: container, profile: profile))
        _liveTv = StateObject(wrappedValue: LivePlace(container: container, profile: profile))
        _movies = StateObject(wrappedValue: TitlePlace(container: container, profile: profile, kind: .movie))
        _shows = StateObject(wrappedValue: TitlePlace(container: container, profile: profile, kind: .show))
        _library = StateObject(wrappedValue: LibraryPlace(container: container, profile: profile))
    }

    var body: some View {
        switch playing {
        case .channel(let channel, let query):
            PlayerView(container: container, profile: profile, query: query, channel: channel, origin: place) {
                playing = nil
            }
        case .title(let watching):
            TitlePlayerView(container: container, profile: profile, watching: watching) { playing = nil }
        case nil:
            NavigationSplitView {
                Sidebar(profile: profile, switchProfile: switchProfile, setUpFromTv: setUpFromTv, place: $place)
                    .navigationSplitViewColumnWidth(min: 170, ideal: 216, max: 280)
            } detail: {
                switch place {
                case .home:
                    TitleStack(path: home, play: playTitle) {
                        HomeView(
                            model: home.home.model, place: home, playChannel: playChannel, playTitle: playTitle,
                            browse: { place = .liveTv })
                    }
                case .liveTv:
                    LiveTvView(place: liveTv, play: playChannel)
                case .movies:
                    titles(in: movies)
                case .shows:
                    titles(in: shows)
                case .library:
                    TitleStack(path: library, play: playTitle) {
                        LibraryView(model: library.library.model, place: library, play: playChannel)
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
            .focusedSceneValue(\.place, $place)
            .focusedSceneValue(\.backups, backups)
            .finds(find)
        }
    }

    private var find: FindAction {
        switch place {
        // What's on Home is a little of everything, so the search is of what there's most of.
        case .home:
            FindAction(label: "Search Channels") {
                place = .liveTv
                liveTv.askForSearch()
            }
        case .liveTv: FindAction(label: "Search Channels", run: liveTv.askForSearch)
        case .movies: FindAction(label: "Search Movies") { search(movies) }
        case .shows: FindAction(label: "Search Shows") { search(shows) }
        case .library: FindAction(label: "Search Library") { search(library) }
        }
    }

    /// From a title's page, back to the list it was opened from.
    private func search(_ place: TitlePath & Searchable) {
        place.pages.removeAll()
        place.askForSearch()
    }

    private func titles(in place: TitlePlace) -> some View {
        TitleStack(path: place, play: playTitle) { TitleBrowserView(place: place) }
            .id(place.kind)
    }

    private func playChannel(_ query: ChannelQuery, _ station: Station) {
        playing = .channel(station.preferred.key, query)
    }

    private func playTitle(_ watching: Watching) { playing = .title(watching) }
}
