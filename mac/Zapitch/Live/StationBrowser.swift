import SwiftUI
import ZapitchCore

/// A category's channels, as rows or as tiles. A click or Return plays one.
struct StationBrowser: View {
    let state: ChannelBrowserUiState
    @Binding var chosen: String?
    let hasKeyboard: Bool
    let toggleFavorite: (Station) -> Void
    let play: (Station) -> Void

    private static let tileWidth: CGFloat = 190
    private static let gap: CGFloat = 14

    var body: some View {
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
                                stations { item, name, chosen, play in
                                    StationTile(item: item, name: name, chosen: chosen, play: play)
                                        .keyboardMark(chosen && hasKeyboard, cornerRadius: 12)
                                }
                            }
                        } else {
                            LazyVStack(spacing: 2) {
                                stations { item, name, chosen, play in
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
                    .padding(.bottom, 17)
                }
                .arrowKeys(
                    through: state.stations.map(\.station.id), from: chosen, across: tiles ? 1 : 0, down: columns
                ) { id in
                    chosen = id
                    scroll.scrollTo(id)
                }
                .onKeyPress(.return) {
                    guard let item = state.stations.first(where: { $0.station.id == chosen }) else { return .ignored }
                    play(item.station)
                    return .handled
                }
                .onAppear {
                    if let chosen { scroll.scrollTo(chosen, anchor: .center) }
                }
            }
        }
    }

    private func stations<Content: View>(
        @ViewBuilder content: @escaping (StationItem, String, Bool, @escaping () -> Void) -> Content
    ) -> some View {
        ForEach(state.stations, id: \.station.id) { item in
            let station = item.station
            let name = GroupPrefix.shared.remove(name: station.name, group: state.group)
            content(item, name, station.id == chosen) { play(station) }
                .contextMenu {
                    Button("Play") { play(station) }
                    Button(item.favoriteAction) { toggleFavorite(station) }
                }
        }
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
