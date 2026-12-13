import SwiftUI
import ZapitchCore

/// Channels by name, from every country and category.
struct ChannelSearchView: View {
    let model: ChannelSearchViewModel
    @Binding var search: SearchField
    @Binding var chosen: String?
    /// With everything found, which zapping goes on through.
    let play: (ChannelSearchUiState, Station) -> Void
    @FocusState private var hasKeyboard: Bool

    var body: some View {
        Observing(model.state) { state in
            Group {
                if state.searching {
                    ProgressView("Searching…")
                } else if state.foundNothing {
                    ContentUnavailableView.search(text: state.text)
                } else {
                    StationRows(
                        stations: state.stations, chosen: $chosen, hasKeyboard: hasKeyboard,
                        toggleFavorite: { model.toggle(station: $0) }, play: { play(state, $0) }
                    ) { _ in }
                    .focused($hasKeyboard)
                    // Other words start at the top.
                    .id(state.text)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .focusedSceneValue(\.keep, keep(state))
        }
        .onChange(of: search.text, initial: true) { _, text in model.search(query: text) }
        .onChange(of: search.entered) {
            Task { await takeKeyboard(has: { hasKeyboard }, ask: startWithFound) }
        }
        .task { if search.inResults { await takeKeyboard(has: { hasKeyboard }, ask: startWithFound) } }
        .onChange(of: hasKeyboard) { if hasKeyboard { search.inResults = true } }
    }

    private func startWithFound() {
        let found = model.state.value.stations.map(\.station.id)
        guard let first = found.first else { return }
        if !found.contains(where: { $0 == chosen }) { chosen = first }
        hasKeyboard = true
    }

    private func keep(_ state: ChannelSearchUiState) -> KeepAction? {
        guard hasKeyboard, let chosen else { return nil }
        return KeepAction(label: "Add to or Remove from Favorites") {
            guard let item = state.stations.first(where: { $0.station.id == chosen }) else { return }
            model.toggle(station: item.station)
        }
    }
}
