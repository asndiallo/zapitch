import SwiftUI
import ZapitchCore

/// Language, then category, then posters, as on the TV. What's typed in the toolbar searches them.
struct TitleBrowserView: View {
    @ObservedObject var place: TitlePlace

    private var isMovies: Bool { place.kind == .movie }

    var body: some View {
        let model = place.browser.model
        Observing(model.state) { state in
            Group {
                if let category = state.categories.first(where: { $0.key == state.category }),
                    !place.search.text.isEmpty
                {
                    TitleSearchView(place: place, category: category)
                        .id(category.key)
                } else {
                    TitleLists(place: place, state: state)
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        }
        .background(.pitch)
        .toolbarBackground(.hidden, for: .windowToolbar)
        .navigationTitle(isMovies ? "Movies" : "Shows")
        .searchField($place.search, prompt: isMovies ? "Search movies" : "Search shows")
    }
}

/// Languages across the top, categories at the side, and the chosen one's titles.
private struct TitleLists: View {
    @ObservedObject var place: TitlePlace
    let state: TitleBrowserUiState

    private enum Area { case groups, categories, titles }
    @FocusState private var area: Area?
    @State private var opened = false
    @State private var listed = ListedTitles()

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Chips(choices: state.groups, chosen: state.group, hasKeyboard: area == .groups) {
                openGroup($0)
            }
            .focused($area, equals: .groups)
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
                titles(state)
            }
        }
        .focusedSceneValue(
            \.lists,
            ListActions(
                category: {
                    state.categories.item($0, from: state.categories.first { $0.key == state.category }).map(
                        openCategory)
                },
                group: { state.groups.item($0, from: state.group).map(openGroup) })
        )
        .overlay {
            if state.groups.isEmpty && state.loading is OperationDone {
                ContentUnavailableView(
                    "None here.", systemImage: "film",
                    description: Text(
                        "Only Xtream sources have them for now, and Countries and themes in Settings can hide them."))
            }
        }
    }

    private func openGroup(_ group: String) {
        place.browser.model.openGroup(group: group)
        area = .groups
    }

    private func openCategory(_ category: TitleCategory) {
        place.browser.model.openCategory(category: category)
        area = .categories
    }

    /// Titles already there stay on screen while newer ones load.
    @ViewBuilder
    private func titles(_ state: TitleBrowserUiState) -> some View {
        let all = listed.of(state) { state.titles }
        if let failed = state.loading as? OperationFailed, all.isEmpty {
            ContentUnavailableView {
                Label("Couldn't load these", systemImage: "wifi.exclamationmark")
            } description: {
                Text(failed.error.message)
            }
        } else if all.isEmpty && state.loading is OperationRunning {
            ProgressView("Loading…").frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            PosterGrid(titles: all, chosen: $place.chosen, hasKeyboard: area == .titles) { place.open($0.key) }
                .focused($area, equals: .titles)
                .onAppear(perform: startWithTitles)
                // Another category starts at its top.
                .id(state.category)
        }
    }

    /// The posters have the keyboard first, once there are any. After that it stays where it was moved to.
    private func startWithTitles() {
        guard !opened else { return }
        opened = true
        var asked = false
        Task {
            // Shown before there was anything to choose, the groups above may have been given it.
            await takeKeyboard(
                unless: { place.search.isTyping }, has: { area != nil && (asked || area != .groups) }
            ) {
                asked = true
                if place.chosen == nil {
                    place.chosen = place.browser.model.state.value.titles.first.map { TitleId($0.key) }
                }
                area = .titles
            }
        }
    }
}

/// What's found in one category, or in all of them once the whole list is downloaded.
private struct TitleSearchView: View {
    @ObservedObject var place: TitlePlace
    let category: TitleCategory
    @StateObject private var held: Held<TitleSearchViewModel>
    @State private var listed = ListedTitles()
    @FocusState private var hasKeyboard: Bool

    init(place: TitlePlace, category: TitleCategory) {
        self.place = place
        self.category = category
        _held = StateObject(
            wrappedValue: Held(place.container.titleSearch(profile: place.profile, category: category.key)))
    }

    var body: some View {
        let model = held.model
        Observing(model.state) { state in
            let all = listed.of(state) { state.titles }
            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 14) {
                    Picker("Search in", selection: $place.scope) {
                        Text(GroupPrefix.shared.remove(name: category.name, group: category.group))
                            .tag(TitleSearchScope.category)
                        Text(place.kind == .movie ? "All movies" : "All shows").tag(TitleSearchScope.all)
                    }
                    .pickerStyle(.segmented)
                    .labelsHidden()
                    .fixedSize()
                    if state.scope == .all { Download(state: state, start: model.download) }
                }
                if state.searching {
                    ProgressView("Searching…").frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if state.foundNothing {
                    ContentUnavailableView.search(text: state.text)
                } else {
                    PosterGrid(titles: all, chosen: $place.found, hasKeyboard: hasKeyboard) { place.open($0.key) }
                        .focused($hasKeyboard)
                        // Other words, or another place to look, start at the top.
                        .id(state.text + state.scope.name)
                }
            }
        }
        .onChange(of: place.search.text, initial: true) { _, text in model.search(text: text) }
        .onChange(of: place.scope, initial: true) { _, scope in model.searchIn(scope: scope) }
        .onChange(of: place.search.entered) {
            Task { await takeKeyboard(has: { hasKeyboard }, ask: startWithFound) }
        }
        .task { if place.search.inResults { await takeKeyboard(has: { hasKeyboard }, ask: startWithFound) } }
        .onChange(of: hasKeyboard) { if hasKeyboard { place.search.inResults = true } }
    }
}

extension TitleSearchView {
    private func startWithFound() {
        let found = held.model.state.value.titles.map { TitleId($0.key) }
        guard let first = found.first else { return }
        if !found.contains(where: { $0 == place.found }) { place.found = first }
        hasKeyboard = true
    }
}

/// Only opened categories can be searched until the whole list has been downloaded once.
private struct Download: View {
    let state: TitleSearchUiState
    let start: () -> Void

    var body: some View {
        let label: LocalizedStringKey =
            state.hasEverything ? "Refresh the whole list" : "Download the whole list to search it all"
        if state.download is OperationRunning {
            ProgressView().controlSize(.small)
            Text("Downloading the list…").foregroundStyle(.softChalk)
        } else {
            Button(action: start) {
                Label(label, systemImage: state.hasEverything ? "arrow.clockwise" : "arrow.down.circle")
            }
            .help(label)
            if let failed = state.download as? OperationFailed {
                Text(failed.error.message).foregroundStyle(.softChalk)
            }
        }
    }
}
