import SwiftUI
import ZapitchCore

/// Country, then category, then channel, side by side as a Mac shows lists.
struct LiveTvView: View {
    let container: AppleContainer
    let profile: Profile
    @StateObject private var browser: Held<ChannelBrowserViewModel>

    /// The channel playing, and the category it was chosen in, which the player zaps through.
    @State private var playing: (query: ChannelQuery, channel: ChannelKey)?

    init(container: AppleContainer, profile: Profile) {
        self.container = container
        self.profile = profile
        _browser = StateObject(wrappedValue: Held(container.liveTv(profile: profile)))
    }

    var body: some View {
        if let playing {
            PlayerView(container: container, profile: profile, query: playing.query, channel: playing.channel) {
                self.playing = nil
            }
        } else {
            browserView
        }
    }

    private var browserView: some View {
        Observing(browser.model.state) { state in
            NavigationSplitView {
                List(state.groups, id: \.self, selection: groupSelection(state)) { group in
                    Text(group)
                }
                .navigationTitle("Live TV")
            } content: {
                List(state.categories, id: \.key, selection: categorySelection(state)) { category in
                    Text(category.name)
                }
            } detail: {
                StationList(state: state, toggleFavorite: { browser.model.toggle(station: $0) }) { station in
                    if let category = state.category {
                        playing = (ChannelQueryInCategory(category: category), station.preferred.key)
                    }
                }
            }
            .overlay {
                if state.loaded && state.groups.isEmpty {
                    ContentUnavailableView(
                        "No channels to show.", systemImage: "tv",
                        description: Text("Add a source, or check Countries and themes in Settings."))
                }
            }
        }
    }

    private func groupSelection(_ state: ChannelBrowserUiState) -> Binding<String?> {
        Binding(get: { state.group }, set: { if let group = $0 { browser.model.openGroup(group: group) } })
    }

    private func categorySelection(_ state: ChannelBrowserUiState) -> Binding<CategoryKey?> {
        Binding(
            get: { state.category },
            set: { key in
                if let category = state.categories.first(where: { $0.key == key }) {
                    browser.model.openCategory(category: category)
                }
            })
    }
}

private struct StationList: View {
    let state: ChannelBrowserUiState
    let toggleFavorite: (Station) -> Void
    let play: (Station) -> Void
    @State private var selected: String?

    var body: some View {
        if state.loadingStations {
            ProgressView("Loading channels…")
        } else {
            List(state.stations, id: \.station.id, selection: $selected) { item in
                HStack {
                    VStack(alignment: .leading) {
                        Text(item.station.name).font(.title3)
                        if let now = item.now {
                            Text(now.title).foregroundStyle(.secondary)
                        }
                    }
                    Spacer()
                    Button {
                        toggleFavorite(item.station)
                    } label: {
                        Image(systemName: item.favorite ? "star.fill" : "star")
                    }
                    .buttonStyle(.borderless)
                    .help(item.favorite ? "Remove from favorites" : "Add to favorites")
                }
                .padding(.vertical, 4)
            }
            // A double-click or Return plays it.
            .contextMenu(forSelectionType: String.self) { _ in
            } primaryAction: { ids in
                if let id = ids.first, let item = state.stations.first(where: { $0.station.id == id }) {
                    play(item.station)
                }
            }
        }
    }
}
