import SwiftUI
import ZapitchCore

/// What someone most likely came for, in the TV's order: what to go on with, then channels, then what's new.
struct HomeView: View {
    let model: HomeViewModel
    @ObservedObject var place: HomePlace
    let playChannel: (ChannelQuery, Station) -> Void
    let playTitle: (Watching) -> Void
    let browse: () -> Void

    enum Row: CaseIterable { case unfinished, myList, recent, favorites, newest }
    @FocusState private var row: Row?
    @State private var myList = ListedTitles()
    @State private var newest = ListedTitles()

    private static let tileWidth: CGFloat = 220

    var body: some View {
        Observing(model.state) { state in
            ScrollViewReader { page in
                ScrollView {
                    VStack(alignment: .leading, spacing: 24) {
                        ForEach(state.rows, id: \.self) { cards($0, state).id($0) }
                    }
                    .padding(.horizontal, 20)
                    .padding(.vertical, 12)
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                // Against the toolbar, it would scroll on beneath it and its title.
                .padding(.top, 1)
                .onChange(of: row) { _, row in
                    guard let row else { return }
                    place.last = row
                    withAnimation { page.scrollTo(row) }
                }
            }
            .overlay { if state.loaded && state.rows.isEmpty { welcome } }
            .focusedSceneValue(\.keep, keep(state))
            .onChange(of: state.favorites.map(\.station.id)) { stayInFavorites(state) }
        }
        .background(.pitch)
        .toolbarBackground(.hidden, for: .windowToolbar)
        .navigationTitle("Home")
        // Back from a page or the player, it's on what was opened.
        .task { await takeKeyboard(has: { row != nil }, ask: start) }
    }

    private var welcome: some View {
        ContentUnavailableView {
            Label("Nothing here yet", systemImage: "house")
        } description: {
            Text("What you watch, your favorites and your list show up here.")
        } actions: {
            Button("Browse Live TV", action: browse).buttonStyle(PrimaryButtonStyle())
        }
    }

    // MARK: The keyboard

    private func start() {
        let state = model.state.value
        guard let wanted = state.rows.first(where: { $0 == place.last }) ?? state.rows.first else { return }
        enter(wanted, state)
    }

    /// To what was chosen in [row], or the first thing in it.
    private func enter(_ row: Row, _ state: HomeUiState) {
        switch row {
        case .unfinished:
            place.unfinished = place.unfinished.among(state.unfinished.map { TitleId($0.playable.title) })
        case .myList: place.myList = place.myList.among(state.myList.map { TitleId($0.key) })
        case .recent: place.recent = place.recent.among(state.recent.map(\.station.id))
        case .favorites: place.favorite = place.favorite.among(state.favorites.map(\.station.id))
        case .newest: place.newest = place.newest.among(state.newest.map { TitleId($0.key) })
        }
        self.row = row
    }

    /// The favorite the keyboard was on may have just been taken out, and their row with it.
    private func stayInFavorites(_ state: HomeUiState) {
        guard place.last == .favorites, row == .favorites || row == nil else { return }
        // Else the row above, so the page stays about where it was.
        let above = state.rows.last { $0 != .newest }
        if let next = above ?? state.rows.first { enter(next, state) }
    }

    private func leave(_ down: Bool, _ state: HomeUiState) {
        if let next = state.rows.item(down ? 1 : -1, from: row) { enter(next, state) }
    }

    /// Only a channel: a title is kept on its page.
    private func keep(_ state: HomeUiState) -> KeepAction? {
        let (stations, chosen): ([StationItem], String?) =
            switch row {
            case .recent: (state.recent, place.recent)
            case .favorites: (state.favorites, place.favorite)
            default: ([], nil)
            }
        guard let item = stations.first(where: { $0.station.id == chosen }) else { return nil }
        return KeepAction(label: item.favoriteAction) { model.toggle(station: item.station) }
    }

    // MARK: Rows

    @ViewBuilder
    private func cards(_ row: Row, _ state: HomeUiState) -> some View {
        switch row {
        case .unfinished: unfinished(state)
        case .myList:
            titles("My list", .myList, myList.of(state) { state.myList }, $place.myList, state)
        case .recent:
            stations("Recent channels", .recent, state.recent, ChannelQueryRecent.shared, $place.recent, state)
        case .favorites:
            stations("Favorites", .favorites, state.favorites, ChannelQueryFavorites.shared, $place.favorite, state)
        case .newest:
            titles("Recently added", .newest, newest.of(state) { state.newest }, $place.newest, state)
        }
    }

    private func unfinished(_ state: HomeUiState) -> some View {
        let resume = { (watched: Watched) in
            place.last = .unfinished
            place.unfinished = watched.id
            playTitle(Watching(playable: watched.item.playable, fromBeginning: false))
        }
        return CardRow(
            heading: "Continue watching", items: state.unfinished.map(Watched.init), chosen: $place.unfinished,
            leave: { leave($0, state) }, open: resume
        ) { watched in
            let item = watched.item
            PosterCard(
                name: item.name, address: item.posterUrl, detail: item.left, progress: item.progress.fraction,
                marked: row == .unfinished && watched.id == place.unfinished
            ) { resume(watched) }
            .contextMenu {
                Button("Resume") { resume(watched) }
                Button("About This Title") { place.open(item.playable.title) }
            }
        }
        .focused($row, equals: .unfinished)
    }

    private func titles(
        _ heading: LocalizedStringKey, _ here: Row, _ listed: [ListedTitle], _ chosen: Binding<TitleId?>,
        _ state: HomeUiState
    ) -> some View {
        let open = { (listed: ListedTitle) in
            place.last = here
            chosen.wrappedValue = listed.id
            place.open(listed.title.key)
        }
        return CardRow(
            heading: heading, items: listed, chosen: chosen, leave: { leave($0, state) }, open: open
        ) { listed in
            PosterCard(
                name: listed.title.name, address: listed.title.posterUrl, detail: listed.summary,
                marked: row == here && listed.id == chosen.wrappedValue
            ) { open(listed) }
        }
        .focused($row, equals: here)
    }

    private func stations(
        _ heading: LocalizedStringKey, _ here: Row, _ items: [StationItem], _ query: ChannelQuery,
        _ chosen: Binding<String?>, _ state: HomeUiState
    ) -> some View {
        let play = { (listed: ListedStation) in
            place.last = here
            chosen.wrappedValue = listed.id
            playChannel(query, listed.item.station)
        }
        return CardRow(
            heading: heading, items: items.map(ListedStation.init), chosen: chosen, leave: { leave($0, state) },
            open: play
        ) { listed in
            let marked = row == here && listed.id == chosen.wrappedValue
            StationTile(item: listed.item, name: listed.item.station.name, chosen: marked) { play(listed) }
                .frame(width: Self.tileWidth)
                .keyboardMark(marked, cornerRadius: 12)
                .contextMenu {
                    Button("Play") { play(listed) }
                    Button(listed.item.favoriteAction) { model.toggle(station: listed.item.station) }
                }
        }
        .focused($row, equals: here)
    }
}

/// Where someone is on Home, kept while something plays.
@MainActor
final class HomePlace: TitlePath {
    @Published var unfinished: TitleId?
    @Published var myList: TitleId?
    @Published var recent: String?
    @Published var favorite: String?
    @Published var newest: TitleId?
    var last: HomeView.Row?
    private(set) lazy var home = Held(container.home(profile: profile))
}

extension HomeUiState {
    /// Those with something in them.
    fileprivate var rows: [HomeView.Row] {
        HomeView.Row.allCases.filter { row in
            switch row {
            case .unfinished: !unfinished.isEmpty
            case .myList: !myList.isEmpty
            case .recent: !recent.isEmpty
            case .favorites: !favorites.isEmpty
            case .newest: !newest.isEmpty
            }
        }
    }
}

extension Optional where Wrapped: Equatable {
    /// This one if it's still among [items], else the first.
    fileprivate func among(_ items: [Wrapped]) -> Wrapped? { items.contains { $0 == self } ? self : items.first }
}
