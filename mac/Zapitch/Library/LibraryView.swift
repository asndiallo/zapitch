import SwiftUI
import ZapitchCore

/// Favorite channels, the list of films and shows to watch, and what was watched, as on the TV.
struct LibraryView: View {
    let model: LibraryViewModel
    @ObservedObject var place: LibraryPlace
    let play: (ChannelQuery, Station) -> Void

    enum Area { case shelves, stations, titles }
    @FocusState private var area: Area?
    @State private var listed = ListedTitles()
    @State private var confirmsClearing = false

    var body: some View {
        Observing(model.state) { state in
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Chips(
                        choices: LibraryShelf.allCases.map(\.label), chosen: state.shelf.label,
                        hasKeyboard: area == .shelves, leave: { if $0 { enter(state) } }
                    ) { label in
                        guard let shelf = LibraryShelf.allCases.first(where: { $0.label == label }) else { return }
                        model.open(target: shelf)
                        area = .shelves
                    }
                    .focused($area, equals: .shelves)
                    tools(state)
                }
                shelf(state)
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .overlay {
                if state.loaded && state.isEmpty {
                    ContentUnavailableView(state.emptyText, systemImage: state.shelf.icon)
                }
            }
        }
        .background(.pitch)
        .toolbarBackground(.hidden, for: .windowToolbar)
        .navigationTitle("Library")
        .task {
            // Back from a page or the player, it's on what was opened.
            let wanted = place.last ?? .shelves
            await takeKeyboard(has: { area != nil }, ask: { area = wanted })
        }
        .onChange(of: area) { _, area in if let area { place.last = area } }
    }

    /// Down from the shelves, to the first thing on this one unless one was chosen.
    private func enter(_ state: LibraryUiState) {
        let titles = state.titles.map { TitleId($0.key) } + state.watched.map { TitleId($0.playable.title) }
        if !titles.isEmpty {
            if !titles.contains(where: { $0 == place.title }) { place.title = titles.first }
            area = .titles
        } else if let first = state.stations.first {
            if !state.stations.contains(where: { $0.station.id == place.station }) { place.station = first.station.id }
            area = .stations
        }
    }

    @ViewBuilder
    private func tools(_ state: LibraryUiState) -> some View {
        if state.shelf == .myList && (!state.titles.isEmpty || state.kind != nil) {
            Picker(
                "Show",
                selection: Binding(get: { state.kind }, set: { model.showOnly(kind: $0) })
            ) {
                Text("All").tag(TitleKind?.none)
                Text("Movies").tag(TitleKind?.some(.movie))
                Text("Shows").tag(TitleKind?.some(.show))
            }
            .pickerStyle(.segmented)
            .labelsHidden()
            .fixedSize()
            Button(action: model.nextOrder) { Label(state.order.label, systemImage: "arrow.up.arrow.down") }
                .help("Change the order")
        }
        if state.shelf == .history && !state.isEmpty {
            Button {
                confirmsClearing = true
            } label: {
                Label("Clear history", systemImage: "trash")
            }
            .confirmationDialog("Clear everything you watched?", isPresented: $confirmsClearing) {
                Button("Clear History", role: .destructive, action: model.clearHistory)
            } message: {
                Text("Where you left off in movies and shows is forgotten too.")
            }
        }
    }

    @ViewBuilder
    private func shelf(_ state: LibraryUiState) -> some View {
        switch state.shelf {
        case .favorites:
            stations(state)
        case .myList:
            PosterGrid(
                titles: listed.of(state) { state.titles }, chosen: $place.title, hasKeyboard: area == .titles
            ) { place.open($0.key) }
            .focused($area, equals: .titles)
        case .history:
            VStack(alignment: .leading, spacing: 20) {
                if !state.watched.isEmpty { watched(state) }
                if !state.stations.isEmpty { stations(state) }
            }
        }
    }

    private func watched(_ state: LibraryUiState) -> some View {
        CardRow(
            heading: "Movies and shows", items: state.watched.map(Watched.init), chosen: $place.title,
            leave: { down in if down && !state.stations.isEmpty { area = .stations } },
            open: { place.open($0.item.playable.title) }
        ) { watched in
            let item = watched.item
            PosterCard(
                name: item.name, address: item.posterUrl, detail: item.episodeCode ?? "",
                progress: item.progress.finished ? 1 : item.progress.fraction,
                marked: area == .titles && watched.id == place.title
            ) {
                place.title = watched.id
                place.open(item.playable.title)
            }
            .contextMenu {
                Button("Remove from History") { model.forget(title: item.playable.title) }
            }
        }
        .focused($area, equals: .titles)
    }

    private func stations(_ state: LibraryUiState) -> some View {
        let isFavorites = state.shelf == .favorites
        return StationRows(
            stations: state.stations, chosen: $place.station, hasKeyboard: area == .stations,
            toggleFavorite: { model.toggle(station: $0) },
            play: { play(state.query, $0) }
        ) { station in
            if isFavorites {
                Button("Move Up") { model.move(station: station, up: true) }
                    .disabled(station.id == state.stations.first?.station.id)
                Button("Move Down") { model.move(station: station, up: false) }
                    .disabled(station.id == state.stations.last?.station.id)
            } else {
                Button("Remove from History") { model.forget(station: station) }
            }
        }
        .focused($area, equals: .stations)
    }
}

/// Where someone is in the library, kept while something plays.
@MainActor
final class LibraryPlace: TitlePath {
    @Published var title: TitleId?
    @Published var station: String?
    var last: LibraryView.Area?
    private(set) lazy var library = Held(container.library(profile: profile))
}

private struct Watched: Identifiable {
    let item: ContinueItem
    let id: TitleId

    init(_ item: ContinueItem) {
        self.item = item
        id = TitleId(item.playable.title)
    }
}

/// A few channels as rows, with [actions] of the list's own in each one's menu.
private struct StationRows<Actions: View>: View {
    let stations: [StationItem]
    @Binding var chosen: String?
    let hasKeyboard: Bool
    let toggleFavorite: (Station) -> Void
    let play: (Station) -> Void
    @ViewBuilder let actions: (Station) -> Actions

    var body: some View {
        GeometryReader { space in
            ScrollViewReader { scroll in
                ScrollView {
                    LazyVStack(spacing: 2) {
                        ForEach(stations, id: \.station.id) { item in
                            let station = item.station
                            StationRow(
                                item: item, name: station.name, chosen: station.id == chosen, width: space.size.width,
                                play: { start(station) }, toggleFavorite: { toggleFavorite(station) }
                            )
                            .keyboardMark(station.id == chosen && hasKeyboard, cornerRadius: 10)
                            .contextMenu {
                                Button("Play") { start(station) }
                                Button(item.favoriteAction) { toggleFavorite(station) }
                                Divider()
                                actions(station)
                            }
                        }
                    }
                    .padding(3)
                    .padding(.bottom, 17)
                }
                .arrowKeys(through: stations.map(\.station.id), from: chosen, down: 1) { id in
                    chosen = id
                    scroll.scrollTo(id)
                }
                .onKeyPress(.return) {
                    guard let station = stations.first(where: { $0.station.id == chosen })?.station else {
                        return .ignored
                    }
                    start(station)
                    return .handled
                }
                .onAppear {
                    if let chosen { scroll.scrollTo(chosen, anchor: .center) }
                }
            }
        }
    }

    private func start(_ station: Station) {
        chosen = station.id
        play(station)
    }
}

extension ContinueItem {
    /// Nil for a movie.
    fileprivate var episodeCode: String? {
        guard let season, let number else { return nil }
        return String(localized: "S\(season.int32Value) E\(number.int32Value)")
    }
}

extension LibraryShelf {
    fileprivate var label: String {
        switch self {
        case .favorites: String(localized: "Favorites")
        case .myList: String(localized: "My list")
        case .history: String(localized: "History")
        }
    }

    fileprivate var icon: String {
        switch self {
        case .favorites: "star"
        case .myList: "plus"
        case .history: "clock"
        }
    }
}

extension MyListOrder {
    fileprivate var label: LocalizedStringKey {
        switch self {
        case .added: "Last added first"
        case .name: "By name"
        case .year: "Newest first"
        case .rating: "Best rated first"
        }
    }
}

extension LibraryUiState {
    fileprivate var emptyText: LocalizedStringKey {
        switch shelf {
        case .favorites: "Press ☆ beside a channel to keep it here."
        case .history: "What you watch shows up here."
        case .myList:
            switch kind {
            case .movie: "No movies in your list."
            case .show: "No shows in your list."
            case nil: "Movies and shows you add to your list show up here."
            }
        }
    }
}
