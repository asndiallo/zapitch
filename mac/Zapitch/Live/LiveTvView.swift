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
                        categories: state.categories, chosen: state.category, group: state.group,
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
        // The window refuses it while it's still putting the list in the player's place, and says nothing when it does.
        Task {
            try? await Task.sleep(for: .milliseconds(250))
            if area == nil || area == .countries { area = .channels }
        }
    }
}

private struct CategoryList: View {
    let categories: [ZapitchCore.Category]
    let chosen: CategoryKey?
    /// The country already shown above, left out of the names.
    let group: String?
    let hasKeyboard: Bool
    let choose: (ZapitchCore.Category) -> Void

    var body: some View {
        ScrollViewReader { scroll in
            ScrollView {
                LazyVStack(spacing: 4) {
                    ForEach(categories, id: \.key) { category in
                        let isChosen = category.key == chosen
                        Button {
                            choose(category)
                        } label: {
                            Text(GroupPrefix.shared.remove(name: category.name, group: group))
                                .fontWeight(isChosen ? .semibold : .regular)
                                .foregroundStyle(isChosen ? .chalk : .softChalk)
                                .lineLimit(1)
                                .padding(.horizontal, 14)
                                .frame(maxWidth: .infinity, minHeight: 38, alignment: .leading)
                                .background(isChosen ? .turf : .clear, in: .rect(cornerRadius: 8))
                                .keyboardMark(isChosen && hasKeyboard, cornerRadius: 8)
                                .contentShape(.rect)
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(isChosen ? .isSelected : [])
                    }
                }
                .padding(3)
            }
            .arrowKeys(through: categories.map(\.key), from: chosen, down: 1) { key in
                guard let category = categories.first(where: { $0.key == key }) else { return }
                choose(category)
                scroll.scrollTo(key)
            }
        }
    }
}
