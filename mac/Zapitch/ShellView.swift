import SwiftUI
import ZapitchCore

/// The places beside their list, or the player in place of both.
struct ShellView: View {
    private static let checkedEvery = Duration.seconds(600)
    let container: AppleContainer
    let profile: Profile
    let switchProfile: (() -> Void)?
    /// Nil while something is asked.
    let actions: ProfileActions?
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
        container: AppleContainer, profile: Profile, switchProfile: (() -> Void)?, actions: ProfileActions?
    ) {
        self.container = container
        self.profile = profile
        self.switchProfile = switchProfile
        self.actions = actions
        _refresher = StateObject(wrappedValue: Refresher(container: container, profile: profile))
        _home = StateObject(wrappedValue: HomePlace(container: container, profile: profile))
        _liveTv = StateObject(wrappedValue: LivePlace(container: container, profile: profile))
        _movies = StateObject(wrappedValue: TitlePlace(container: container, profile: profile, kind: .movie))
        _shows = StateObject(wrappedValue: TitlePlace(container: container, profile: profile, kind: .show))
        _library = StateObject(wrappedValue: LibraryPlace(container: container, profile: profile))
    }

    var body: some View {
        content.onChange(of: profile.sources) { follow() }
    }

    /// Another device can remove a source while this one plays it, and its login must not be used after that.
    private func follow() {
        for place in [home, movies, shows, library] as [TitlePath] { place.follow(profile) }
        refresher.profile = profile
        if case .title(let watching) = playing, !profile.has(source: watching.playable.title.source) { playing = nil }
    }

    @ViewBuilder
    private var content: some View {
        switch playing {
        case .channel(let channel, let query):
            PlayerView(container: container, profile: profile, query: query, channel: channel, origin: place) {
                playing = nil
            }
        case .title(let watching):
            TitlePlayerView(container: container, profile: profile, watching: watching) { playing = nil }
        case nil:
            NavigationSplitView {
                Sidebar(profile: profile, switchProfile: switchProfile, sync: { actions?.sync() }, place: $place)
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
                    // It opens no pages, but without a stack of its own, a title's page left open elsewhere stays on top.
                    NavigationStack { LiveTvView(place: liveTv, play: playChannel) }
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
            .task(id: profile.sources) {
                // Neither changes, and any thread may use them.
                nonisolated(unsafe) let (container, profile) = (container, profile)
                try? await container.loadArrivals(profile: profile)
            }
            .toolbar { RefreshButton(container: container, refresher: refresher) }
            .focusedSceneValue(\.refresher, refresher)
            .focusedSceneValue(\.place, $place)
            .focusedSceneValue(\.profileActions, actions)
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
        TitleStack(path: place, play: playTitle) {
            TitleBrowserView(place: place).id(ObjectIdentifier(place.browser))
        }
        .id(place.kind)
    }

    private func playChannel(_ query: ChannelQuery, _ station: Station) {
        playing = .channel(station.preferred.key, query)
    }

    private func playTitle(_ watching: Watching) { playing = .title(watching) }
}
