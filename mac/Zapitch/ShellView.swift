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
    @StateObject private var live: LiveWatch
    @StateObject private var settings: Held<SettingsViewModel>
    @State private var watching: Watching?
    private var playsNothing: Bool { live.session == nil && watching == nil }

    init(
        container: AppleContainer, profile: Profile, switchProfile: (() -> Void)?, actions: ProfileActions?
    ) {
        self.container = container
        self.profile = profile
        self.switchProfile = switchProfile
        self.actions = actions
        _refresher = StateObject(wrappedValue: Refresher(container: container, profile: profile))
        _home = StateObject(wrappedValue: HomePlace(container: container, profile: profile))
        _settings = StateObject(wrappedValue: Held(container.settings()))
        _live = StateObject(wrappedValue: LiveWatch(container: container, profile: profile))
        _liveTv = StateObject(wrappedValue: LivePlace(container: container, profile: profile))
        _movies = StateObject(wrappedValue: TitlePlace(container: container, profile: profile, kind: .movie))
        _shows = StateObject(wrappedValue: TitlePlace(container: container, profile: profile, kind: .show))
        _library = StateObject(wrappedValue: LibraryPlace(container: container, profile: profile))
    }

    var body: some View {
        Observing(settings.model.playback) { playback in
            content.focusedSceneValue(
                \.whileBrowsing,
                Binding(get: { playback.whileBrowsing }, set: { settings.model.chooseWhileBrowsing(kept: $0) })
            )
            .focusedSceneValue(
                \.livePause,
                Binding(get: { playback.livePause }, set: { settings.model.chooseLivePause(livePause: $0) }))
        }
        .onChange(of: profile.sources) { follow() }
        // It plays on only beside the lists of Live TV.
        .onChange(of: place) { live.stop() }
        // The window closed, or another profile was chosen. The lists come and go while SwiftUI puts them back in the
        // player's place, so they can't tell.
        .onDisappear(perform: live.stop)
    }

    /// Another device can remove a source while this one plays it, and its login must not be used after that.
    private func follow() {
        for place in [home, movies, shows, library] as [TitlePath] { place.follow(profile) }
        refresher.profile = profile
        live.follow(profile)
        if let watching, !profile.has(source: watching.playable.title.source) { self.watching = nil }
    }

    @ViewBuilder
    private var content: some View {
        if live.isFull, let session = live.session {
            PlayerView(container: container, profile: profile, live: live, session: session)
        } else if let watching {
            TitlePlayerView(container: container, profile: profile, watching: watching) { self.watching = nil }
        } else {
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
                    NavigationStack { LiveTvView(place: liveTv, live: live, play: playChannel) }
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
            .task(id: playsNothing) {
                guard playsNothing else { return }
                // A Mac can leave the app open for days. After sleep, the next check comes at once.
                while !Task.isCancelled {
                    container.refreshIfDue(profile: profile)
                    try? await Task.sleep(for: Self.checkedEvery)
                }
            }
            .task(id: Arrivals(sources: profile.sources, wanted: playsNothing)) {
                guard playsNothing else { return }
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
        live.play(station, from: query, origin: place)
    }

    private func playTitle(_ watching: Watching) {
        live.stop()
        self.watching = watching
    }

    private struct Arrivals: Equatable {
        let sources: Set<AnyHashable>
        let wanted: Bool
    }
}
