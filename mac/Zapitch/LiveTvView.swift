import SwiftUI
import ZapitchCore

/// Country, then category, then channel, side by side as a Mac shows lists.
struct LiveTvView: View {
    @StateObject private var browser: Held<ChannelBrowserViewModel>

    init(container: AppleContainer, profile: Profile) {
        _browser = StateObject(wrappedValue: Held(container.liveTv(profile: profile)))
    }

    var body: some View {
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
                StationList(state: state) { browser.model.toggle(station: $0) }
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

    var body: some View {
        if state.loadingStations {
            ProgressView("Loading channels…")
        } else {
            List(state.stations, id: \.station.id) { item in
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
        }
    }
}
