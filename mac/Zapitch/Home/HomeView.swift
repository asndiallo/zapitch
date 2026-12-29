import SwiftUI
import ZapitchCore

/// What someone most likely came for, what to go on with, then channels, what's new, and what's like the last ones watched.
struct HomeView: View {
    let model: HomeViewModel
    @ObservedObject var place: HomePlace
    let playChannel: (ChannelQuery, Station) -> Void
    let playTitle: (Watching) -> Void
    let browse: () -> Void

    enum Row: CaseIterable { case unfinished, myList, recent, favorites, newest, suggested, alsoSuggested }
    @FocusState private var row: Row?
    @State private var myList = ListedTitles()
    @State private var newest = ListedTitles()
    @State private var suggested = ListedTitles()
    @State private var alsoSuggested = ListedTitles()

    private static let tileWidth: CGFloat = 220

    var body: some View {
        Observing(model.state) { state in
            VStack(spacing: 0) {
                if let about = state.featured(place.shown) { top(about) }
                rows(state)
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

    // MARK: The top

    private func top(_ about: Featured) -> some View {
        Observing(model.look) { look in
            let title = about.title.map(TitleId.init)
            let known = look.flatMap { title != nil && TitleId($0.key) == title ? $0 : nil }
            FeaturedCard(about: about, look: known)
                .padding(.horizontal, 23)
                .padding(.top, 8)
                .background(alignment: .top) {
                    Backdrop(address: known?.pictureUrl).ignoresSafeArea()
                }
        }
        .onChange(of: about.title.map(TitleId.init), initial: true) {
            model.look(key: about.title, pictureUrl: about.watched?.backdropUrl)
        }
        // Behind the rows, which the picture reaches.
        .zIndex(-1)
    }

    private func rows(_ state: HomeUiState) -> some View {
        ScrollViewReader { page in
            ScrollView {
                VStack(alignment: .leading, spacing: 24) {
                    ForEach(state.rows, id: \.self) { cards($0, state).id($0) }
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 12)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .onChange(of: row) { _, row in
                guard let row else { return }
                place.last = row
                place.shown = card(in: row)
                // Up under what's said about it.
                withAnimation { page.scrollTo(row, anchor: .top) }
            }
            .onChange(of: row.flatMap(card)) { _, card in
                if let card { place.shown = card }
            }
        }
    }

    /// The one the arrow keys are on in [row].
    private func card(in row: Row) -> HomeCard? {
        switch row {
        case .unfinished: place.unfinished.map(HomeCard.unfinished)
        case .myList: place.myList.map(HomeCard.myList)
        case .recent: place.recent.map(HomeCard.recent)
        case .favorites: place.favorite.map(HomeCard.favorite)
        case .newest: place.newest.map(HomeCard.newest)
        case .suggested, .alsoSuggested: suggestedCard(in: row, place.suggested[row])
        }
    }

    private func suggestedCard(in row: Row, _ id: TitleId?) -> HomeCard? {
        guard let id, let suggestion = model.state.value.suggestion(row) else { return nil }
        return .suggested(because: TitleId(suggestion.because), id)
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
        case .suggested, .alsoSuggested:
            let titles = state.suggestion(row)?.titles ?? []
            place.suggested[row] = place.suggested[row].among(titles.map { TitleId($0.key) })
        }
        self.row = row
    }

    /// The favorite the keyboard was on may have just been taken out, and their row with it.
    private func stayInFavorites(_ state: HomeUiState) {
        guard place.last == .favorites, row == .favorites || row == nil else { return }
        // Else the row above, so the page stays about where it was.
        let above = state.rows.last { ![.newest, .suggested, .alsoSuggested].contains($0) }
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
        case .suggested: suggestions(row, suggested, state)
        case .alsoSuggested: suggestions(row, alsoSuggested, state)
        }
    }

    @ViewBuilder
    private func suggestions(_ row: Row, _ listed: ListedTitles, _ state: HomeUiState) -> some View {
        if let suggestion = state.suggestion(row) {
            titles(
                "Because you watched \(suggestion.name)", row, listed.of(state) { suggestion.titles },
                $place.suggested[row], state)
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
            WideCard(item: item, marked: row == .unfinished && watched.id == place.unfinished) { resume(watched) }
                .onPointerRest { place.shown = .unfinished(watched.id) }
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
            .onPointerRest {
                place.shown =
                    switch here {
                    case .myList: .myList(listed.id)
                    case .suggested, .alsoSuggested: suggestedCard(in: here, listed.id)
                    default: .newest(listed.id)
                    }
            }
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
                .onPointerRest { place.shown = here == .recent ? .recent(listed.id) : .favorite(listed.id) }
                .keyboardMark(marked, cornerRadius: 12)
                .contextMenu {
                    Button("Play") { play(listed) }
                    Button(listed.item.favoriteAction) { model.toggle(station: listed.item.station) }
                }
        }
        .focused($row, equals: here)
    }
}

/// A title to go on with, as its wide picture.
private struct WideCard: View {
    let item: ContinueItem
    let marked: Bool
    let resume: () -> Void
    @State private var pointed = false

    var body: some View {
        Button(action: resume) {
            VStack(alignment: .leading, spacing: 6) {
                WidePicture(
                    address: item.backdropUrl, poster: item.posterUrl, progress: item.progress.fraction,
                    pointed: pointed, marked: marked)
                HStack(spacing: 8) {
                    Text(item.name).font(.strong)
                    Spacer(minLength: 0)
                    Text(item.left).font(.small).foregroundStyle(.softChalk).layoutPriority(1)
                }
            }
            .lineLimit(1)
            .frame(width: WidePicture.width, alignment: .leading)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .onHover { pointed = $0 }
        .help(item.name)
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
    /// By row, of those that suggest something.
    @Published var suggested: [HomeView.Row: TitleId] = [:]
    var last: HomeView.Row?
    /// The card the top says more about.
    @Published var shown: HomeCard?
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
            case .suggested, .alsoSuggested: suggestion(row) != nil
            }
        }
    }

    /// What [row] suggests, if it's one that does and there's enough to.
    fileprivate func suggestion(_ row: HomeView.Row) -> Suggestion? {
        switch row {
        case .suggested: suggestions.first
        case .alsoSuggested: suggestions.dropFirst().first
        default: nil
        }
    }
}

extension Optional where Wrapped: Equatable {
    /// This one if it's still among [items], else the first.
    fileprivate func among(_ items: [Wrapped]) -> Wrapped? { items.contains { $0 == self } ? self : items.first }
}
