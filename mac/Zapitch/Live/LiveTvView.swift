import SwiftUI
import ZapitchCore

/// Country, then category, then channel, as on the TV.
struct LiveTvView: View {
    let model: ChannelBrowserViewModel
    /// The channel the arrow keys are on.
    @Binding var chosen: String?
    let play: (ChannelQuery, Station) -> Void

    private enum Area { case countries, categories, channels }
    /// The list the arrow keys go through.
    @FocusState private var area: Area?
    @State private var opened = false

    var body: some View {
        Observing(model.state) { state in
            VStack(alignment: .leading, spacing: 14) {
                Chips(choices: state.groups, chosen: state.group, hasKeyboard: area == .countries) {
                    model.openGroup(group: $0)
                    area = .countries
                }
                .focused($area, equals: .countries)
                HStack(alignment: .top, spacing: 20) {
                    CategoryList(
                        categories: state.categories, key: \.key, chosen: state.category,
                        name: { GroupPrefix.shared.remove(name: $0.name, group: state.group) },
                        hasKeyboard: area == .categories
                    ) {
                        model.openCategory(category: $0)
                        area = .categories
                    }
                    .focused($area, equals: .categories)
                    .frame(width: 184)
                    if state.loadingStations || !state.loaded {
                        ProgressView("Loading channels…").frame(maxWidth: .infinity, maxHeight: .infinity)
                    } else {
                        StationBrowser(
                            state: state, chosen: $chosen, hasKeyboard: area == .channels,
                            toggleFavorite: { model.toggle(station: $0) }
                        ) { station in
                            guard let category = state.category else { return }
                            chosen = station.id
                            play(ChannelQueryInCategory(category: category), station)
                        }
                        .focused($area, equals: .channels)
                        .onAppear(perform: startWithChannels)
                        // Another category starts at its top.
                        .id(state.category)
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .overlay {
                if state.loaded && state.groups.isEmpty {
                    ContentUnavailableView(
                        "No channels to show.", systemImage: "tv",
                        description: Text("Add a source, or check Countries and themes in Settings."))
                }
            }
            .toolbar {
                let tiles = state.view == .tiles
                let label: LocalizedStringKey = tiles ? "Show as a list" : "Show as tiles"
                Button {
                    model.switchView()
                } label: {
                    Label(label, systemImage: tiles ? "list.bullet" : "square.grid.2x2")
                }
                .help(label)
                .disabled(state.groups.isEmpty)
            }
        }
        .background(.pitch)
        .toolbarBackground(.hidden, for: .windowToolbar)
        .navigationTitle("Live TV")
    }

    /// The channels have the keyboard first, once there are any. After that it stays where it was moved to.
    private func startWithChannels() {
        guard !opened else { return }
        opened = true
        var asked = false
        Task {
            // Shown before there was anything to choose, the countries above may have been given it.
            await takeKeyboard(has: { area != nil && (asked || area != .countries) }) {
                asked = true
                area = .channels
            }
        }
    }
}
