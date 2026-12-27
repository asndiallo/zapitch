import SwiftUI
import ZapitchCore

/// Country, then category, then channel, as on the TV.
struct LiveTvView: View {
    @ObservedObject var place: LivePlace
    let live: LiveWatch
    let play: (ChannelQuery, Station) -> Void

    var body: some View {
        // What's found comes from every category, and the details are read for the one that's open.
        BesideLists(live: live, details: place.search.text.isEmpty ? place.browser.model : nil) {
            if place.search.text.isEmpty {
                ChannelLists(place: place, play: play)
            } else {
                ChannelSearchView(model: place.finder.model, search: $place.search, chosen: $place.found) {
                    play(ChannelQuerySearch(text: $0.text), $1)
                }
                .padding(.horizontal, 20)
                .padding(.top, 12)
            }
        }
        .background(.pitch)
        .toolbarBackground(.hidden, for: .windowToolbar)
        .navigationTitle("Live TV")
        .searchField($place.search, prompt: "Search channels")
    }
}

/// Countries across the top, categories at the side, and the chosen one's channels.
private struct ChannelLists: View {
    @ObservedObject var place: LivePlace
    let play: (ChannelQuery, Station) -> Void

    private enum Area { case countries, categories, channels }
    /// The list the arrow keys go through.
    @FocusState private var area: Area?
    @State private var opened = false

    private var model: ChannelBrowserViewModel { place.browser.model }

    var body: some View {
        Observing(model.state) { state in
            VStack(alignment: .leading, spacing: 14) {
                Chips(choices: state.groups, chosen: state.group, hasKeyboard: area == .countries) {
                    openGroup($0)
                }
                .focused($area, equals: .countries)
                HStack(alignment: .top, spacing: 20) {
                    CategoryList(
                        categories: state.categories, key: \.key, chosen: state.category,
                        name: { GroupPrefix.shared.remove(name: $0.name, group: state.group) },
                        hasKeyboard: area == .categories
                    ) {
                        openCategory($0)
                    }
                    .focused($area, equals: .categories)
                    .frame(width: 184)
                    if state.loadingStations || !state.loaded {
                        ProgressView("Loading channels…").frame(maxWidth: .infinity, maxHeight: .infinity)
                    } else {
                        StationBrowser(
                            state: state, chosen: $place.chosen, hasKeyboard: area == .channels,
                            toggleFavorite: { model.toggle(station: $0) },
                            play: { station in
                                guard let category = state.category else { return }
                                place.chosen = station.id
                                play(ChannelQueryInCategory(category: category), station)
                            },
                            look: { model.look(station: $0) }
                        )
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
            .focusedSceneValue(
                \.lists,
                ListActions(
                    category: {
                        state.categories.item($0, from: state.categories.first { $0.key == state.category }).map(
                            openCategory)
                    },
                    group: { state.groups.item($0, from: state.group).map(openGroup) },
                    switchView: model.switchView)
            )
            .focusedSceneValue(\.keep, keep(state))
            .toolbar {
                let tiles = state.view == .tiles
                let label: LocalizedStringKey = tiles ? "Show as a list" : "Show as tiles"
                Button {
                    model.switchView()
                } label: {
                    Label(label, systemImage: tiles ? "list.bullet" : "square.grid.2x2")
                }
                .help("\(Text(label)) (⇧⌘L)")
                .disabled(state.groups.isEmpty)
            }
        }
    }

    private func openGroup(_ group: String) {
        model.openGroup(group: group)
        area = .countries
    }

    private func openCategory(_ category: ZapitchCore.Category) {
        model.openCategory(category: category)
        area = .categories
    }

    /// The channel is only looked up once asked for, as there can be thousands.
    private func keep(_ state: ChannelBrowserUiState) -> KeepAction? {
        guard area == .channels, let id = place.chosen else { return nil }
        return KeepAction(label: "Add to or Remove from Favorites") {
            guard let item = state.stations.first(where: { $0.station.id == id }) else { return }
            model.toggle(station: item.station)
        }
    }

    /// The channels have the keyboard first, once there are any. After that it stays where it was moved to.
    private func startWithChannels() {
        guard !opened else { return }
        opened = true
        var asked = false
        Task {
            // Shown before there was anything to choose, the countries above may have been given it.
            await takeKeyboard(
                unless: { place.search.isTyping }, has: { area != nil && (asked || area != .countries) }
            ) {
                asked = true
                if place.chosen == nil { place.chosen = model.state.value.stations.first?.station.id }
                area = .channels
            }
        }
    }
}
