import SwiftUI
import ZapitchCore

/// A category's channels, as rows or as tiles. A click or Return plays one.
struct StationBrowser: View {
    let state: ChannelBrowserUiState
    @Binding var chosen: String?
    let hasKeyboard: Bool
    let toggleFavorite: (Station) -> Void
    let play: (Station) -> Void
    /// Someone stopped on it, with the arrow keys or the mouse.
    let look: (Station) -> Void

    @State private var listed = ListedStations()
    @Environment(\.coveredBelow) private var coveredBelow

    private static let tileWidth: CGFloat = 190
    private static let gap: CGFloat = 14

    var body: some View {
        let all = listed.of(state)
        GeometryReader { space in
            let tiles = state.view == .tiles
            let columns = tiles ? max(1, Int((space.size.width + Self.gap) / (Self.tileWidth + Self.gap))) : 1
            ScrollViewReader { scroll in
                ScrollView {
                    Group {
                        if tiles {
                            LazyVGrid(
                                columns: Array(repeating: GridItem(spacing: Self.gap), count: columns),
                                spacing: Self.gap
                            ) {
                                stations(all) { item, name, chosen, play in
                                    StationTile(item: item, name: name, chosen: chosen, play: play)
                                        .keyboardMark(chosen && hasKeyboard, cornerRadius: 12)
                                }
                            }
                        } else {
                            LazyVStack(spacing: 2) {
                                stations(all) { item, name, chosen, play in
                                    StationRow(
                                        item: item, name: name, chosen: chosen, width: space.size.width, play: play,
                                        toggleFavorite: { toggleFavorite(item.station) }
                                    )
                                    .keyboardMark(chosen && hasKeyboard, cornerRadius: 10)
                                }
                            }
                        }
                    }
                    .padding(3)
                    .padding(.bottom, 17 + coveredBelow)
                }
                .arrowKeys(
                    through: all.map(\.id), from: chosen, across: tiles ? 1 : 0, down: columns
                ) { id in
                    chosen = id
                    scroll.scrollTo(id)
                }
                .onKeyPress(.return) {
                    guard let item = all.first(where: { $0.id == chosen })?.item else { return .ignored }
                    play(item.station)
                    return .handled
                }
                .onChange(of: chosen, initial: true) {
                    if let item = all.first(where: { $0.id == chosen })?.item { look(item.station) }
                }
                .onAppear {
                    if let chosen { scroll.scrollTo(chosen, anchor: .center) }
                }
            }
        }
    }

    private func stations<Content: View>(
        _ all: [ListedStation],
        @ViewBuilder content: @escaping (StationItem, String, Bool, @escaping () -> Void) -> Content
    ) -> some View {
        ForEach(all) { listed in
            let item = listed.item
            let station = item.station
            let name = GroupPrefix.shared.remove(name: station.name, group: state.group)
            content(item, name, listed.id == chosen) { play(station) }
                .onPointerRest { look(station) }
                .contextMenu {
                    Button("Play") { play(station) }
                    Button(item.favoriteAction) { toggleFavorite(station) }
                }
        }
    }
}

struct ListedStation: Identifiable {
    let id: String
    let item: StationItem

    init(_ item: StationItem) {
        id = item.station.id
        self.item = item
    }
}

/// The stations with their ids. Kotlin works an id out each time it's asked, too slow for thousands at every key press,
/// so it's done once for each new state.
@MainActor
private final class ListedStations {
    private var state: ChannelBrowserUiState?
    private var stations: [ListedStation] = []

    func of(_ state: ChannelBrowserUiState) -> [ListedStation] {
        if state !== self.state {
            self.state = state
            stations = state.stations.map(ListedStation.init)
        }
        return stations
    }
}

extension StationItem {
    var favoriteAction: LocalizedStringKey { favorite ? "Remove from favorites" : "Add to favorites" }

    /// "4K · FHD · HD", or nil when there's nothing to choose.
    var qualities: String? {
        let all = station.resolutions()
        guard !all.isEmpty else { return nil }
        return all.map { $0.isEmpty ? String(localized: "Standard") : $0 }.joined(separator: " · ")
    }
}
