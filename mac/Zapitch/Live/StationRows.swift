import SwiftUI
import ZapitchCore

/// A few channels as rows, with [actions] of the list's own in each one's menu.
struct StationRows<Actions: View>: View {
    let stations: [StationItem]
    @Binding var chosen: String?
    let hasKeyboard: Bool
    let toggleFavorite: (Station) -> Void
    let play: (Station) -> Void
    @ViewBuilder let actions: (Station) -> Actions
    @Environment(\.coveredBelow) private var coveredBelow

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
                                actions(station)
                            }
                        }
                    }
                    .padding(3)
                    .padding(.bottom, 17 + coveredBelow)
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
