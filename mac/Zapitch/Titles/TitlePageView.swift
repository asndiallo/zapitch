import SwiftUI
import ZapitchCore

/// What a movie or a show is about, where to go on, its episodes, and others like it.
struct TitlePageView: View {
    @ObservedObject var visit: TitleVisit
    let play: (Watching) -> Void
    let open: (TitleKey) -> Void
    let back: () -> Void

    @FocusState private var area: TitleVisit.Area?
    @State private var confirmsForgetting = false

    private static let textWidth: CGFloat = 560
    private static let toolbarHeight: CGFloat = 52

    var body: some View {
        Observing(visit.model.state) { state in
            ScrollViewReader { page in
                ScrollView {
                    VStack(alignment: .leading, spacing: 28) {
                        about(state).id(TitleVisit.Area.actions)
                        if let seasons = state.details?.seasons, !seasons.isEmpty {
                            episodes(state, seasons).id(TitleVisit.Area.episodes)
                        }
                        if !state.similar.isEmpty { similar(state).id(TitleVisit.Area.similar) }
                    }
                    .padding(.horizontal, 28)
                    .padding(.vertical, 20)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(alignment: .top) {
                        // Up behind the toolbar, which the page scrolls under.
                        Backdrop(address: state.details?.backdropUrl).padding(.top, -Self.toolbarHeight)
                    }
                }
                .onChange(of: area) { _, area in
                    guard let area else { return }
                    visit.area = area
                    withAnimation { page.scrollTo(area == .seasons ? .episodes : area) }
                }
            }
            .navigationTitle(state.title?.name ?? "")
            .focusedSceneValue(
                \.keep,
                KeepAction(
                    label: state.inMyList ? "Remove from My List" : "Add to My List", run: visit.model.toggleMyList))
        }
        .background(.pitch)
        .toolbarBackground(.hidden, for: .windowToolbar)
        .background { shortcuts }
        .task { await takeKeyboard(has: { area != nil }, ask: { area = visit.area }) }
    }

    /// Back, with the keys a Mac has for it.
    private var shortcuts: some View {
        Group {
            Button("Back", action: back).keyboardShortcut(.cancelAction)
            Button("Back", action: back).keyboardShortcut("[", modifiers: .command)
        }
        .opacity(0)
        .accessibilityHidden(true)
    }

    // MARK: About

    private func about(_ state: TitleUiState) -> some View {
        HStack(alignment: .top, spacing: 28) {
            VStack(alignment: .leading, spacing: 14) {
                if let title = state.title {
                    Text(title.name).font(.hero).lineLimit(2)
                    Text(title.facts(state.details)).foregroundStyle(.softChalk)
                }
                if let plot = state.details?.plot { Text(plot).font(.reading).lineSpacing(3) }
                actions(state)
                if let resumes = state.target?.resumes, state.target?.episode == nil {
                    FractionBar(done: resumes.fraction).frame(width: 220)
                }
                if let failed = state.loading as? OperationFailed { Text(failed.error.message) }
                credits(state.details)
            }
            .frame(maxWidth: Self.textWidth, alignment: .leading)
            .textSelection(.enabled)
            Spacer(minLength: 0)
            if state.details?.backdropUrl == nil && !(state.loading is OperationRunning) {
                Poster(address: state.title?.posterUrl, width: 200)
            }
        }
        // As tall as a backdrop needs to be seen, whatever there is to say.
        .frame(minHeight: 300, alignment: .top)
    }

    @ViewBuilder
    private func credits(_ details: TitleDetails?) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            if let director = details?.director { Text("Directed by \(director)") }
            if let cast = details?.cast { Text("With \(cast)").lineLimit(3) }
        }
        .font(.small)
        .foregroundStyle(.softChalk)
    }

    private func actions(_ state: TitleUiState) -> some View {
        let offered = offeredActions(state)
        let chosen = offered.contains(visit.action) ? visit.action : offered[0]
        return HStack(spacing: 10) {
            if state.target == nil && state.loading is OperationRunning { ProgressView().controlSize(.small) }
            ForEach(offered, id: \.self) { action in
                button(action, state).keyboardMark(
                    area == .actions && action == chosen, cornerRadius: 18, accented: action == .play)
            }
        }
        .padding(4)
        .arrowKeys(through: offered, from: chosen, across: 1, leave: { go($0, from: .actions, state) }) {
            visit.action = $0
        }
        .onKeyPress(.return) {
            run(chosen, state)
            return .handled
        }
        .focused($area, equals: .actions)
        .confirmationDialog("Remove this from your history?", isPresented: $confirmsForgetting) {
            Button("Remove from History", role: .destructive) { visit.model.removeFromHistory() }
        } message: {
            Text("Where you left off is forgotten too.")
        }
    }

    private func offeredActions(_ state: TitleUiState) -> [TitleAction] {
        var offered: [TitleAction] = []
        if let target = state.target {
            offered.append(.play)
            if target.resumes != nil { offered.append(.startOver) }
        } else if state.loading is OperationFailed {
            offered.append(.retry)
        }
        offered.append(.myList)
        // Last, out of the way.
        if state.inHistory { offered.append(.forget) }
        return offered
    }

    @ViewBuilder
    private func button(_ action: TitleAction, _ state: TitleUiState) -> some View {
        let press = {
            visit.action = action
            run(action, state)
        }
        switch action {
        case .play:
            Button(action: press) { Label(state.target?.label ?? "", systemImage: "play.fill").frame(minHeight: 22) }
                .buttonStyle(PrimaryButtonStyle())
        case .startOver: IconButton("Start over", icon: "arrow.counterclockwise", press: press)
        case .retry: IconButton("Try again", icon: "arrow.clockwise", press: press)
        case .myList:
            IconButton(
                state.inMyList ? "Remove from my list" : "Add to my list", icon: state.inMyList ? "checkmark" : "plus",
                press: press)
        case .forget: IconButton("Remove from history", icon: "trash", press: press)
        }
    }

    private func run(_ action: TitleAction, _ state: TitleUiState) {
        switch action {
        case .play: watch(state, state.target?.episode, fromBeginning: false)
        case .startOver: watch(state, state.target?.episode, fromBeginning: true)
        case .retry: visit.model.load()
        case .myList: visit.model.toggleMyList()
        case .forget: confirmsForgetting = true
        }
    }

    private func watch(_ state: TitleUiState, _ episode: Episode?, fromBeginning: Bool) {
        guard let title = state.title else { return }
        let playable = PlayableKey(title: title.key, episode: episode.map { KotlinLong(value: $0.id) })
        play(Watching(playable: playable, fromBeginning: fromBeginning))
    }

    // MARK: Episodes and others like it

    private func episodes(_ state: TitleUiState, _ seasons: [Season]) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            if seasons.count > 1 {
                Chips(
                    choices: seasons.map(\.label),
                    chosen: seasons.first { $0.number == state.season?.int32Value }?.label,
                    hasKeyboard: area == .seasons, leave: { go($0, from: .seasons, state) }
                ) { label in
                    guard let season = seasons.first(where: { $0.label == label }) else { return }
                    visit.model.openSeason(number: season.number)
                    area = .seasons
                }
                .focused($area, equals: .seasons)
            }
            CardRow(
                heading: nil, items: state.episodes.map(ListedEpisode.init),
                chosen: $visit.episode, leave: { go($0, from: .episodes, state) },
                open: { watch(state, $0.item.episode, fromBeginning: false) }
            ) { listed in
                EpisodeCard(item: listed.item, marked: area == .episodes && listed.id == visit.episode) {
                    visit.area = .episodes
                    visit.episode = listed.id
                    watch(state, listed.item.episode, fromBeginning: false)
                }
            }
            .focused($area, equals: .episodes)
            .id(state.season)
            .onAppear { if visit.episode == nil { visit.episode = state.target?.episode?.id } }
        }
    }

    private func similar(_ state: TitleUiState) -> some View {
        CardRow(
            heading: "More like this", items: visit.listedSimilar.of(state) { state.similar }, chosen: $visit.similar,
            leave: { go($0, from: .similar, state) }, open: { open($0.title.key) }
        ) { listed in
            PosterCard(
                name: listed.title.name, address: listed.title.posterUrl, detail: listed.summary,
                marked: area == .similar && listed.id == visit.similar
            ) {
                visit.area = .similar
                visit.similar = listed.id
                open(listed.title.key)
            }
        }
        .focused($area, equals: .similar)
    }

    /// Up or down to the next part of the page that's there.
    private func go(_ down: Bool, from: TitleVisit.Area, _ state: TitleUiState) {
        let seasons = state.details?.seasons.count ?? 0
        var parts: [TitleVisit.Area] = [.actions]
        if seasons > 1 { parts.append(.seasons) }
        if seasons > 0 { parts.append(.episodes) }
        if !state.similar.isEmpty { parts.append(.similar) }
        guard let index = parts.firstIndex(of: from) else { return }
        let next = index + (down ? 1 : -1)
        guard parts.indices.contains(next) else { return }
        area = parts[next]
        if area == .similar, visit.similar == nil { visit.similar = state.similar.first.map { TitleId($0.key) } }
        if area == .episodes, !state.episodes.contains(where: { $0.episode.id == visit.episode }) {
            visit.episode = state.episodes.first?.episode.id
        }
    }
}

/// A round button that says what it does when pointed at.
private struct IconButton: View {
    let label: LocalizedStringKey
    let icon: String
    let press: () -> Void
    @State private var pointed = false

    init(_ label: LocalizedStringKey, icon: String, press: @escaping () -> Void) {
        self.label = label
        self.icon = icon
        self.press = press
    }

    var body: some View {
        Button(action: press) {
            Image(systemName: icon)
                .fontWeight(.semibold)
                .frame(width: 36, height: 36)
                .background(pointed ? .lightTurf : .turf, in: .circle)
                .contentShape(.circle)
        }
        .buttonStyle(.plain)
        .onHover { pointed = $0 }
        .help(label)
        .accessibilityLabel(label)
    }
}

private struct ListedEpisode: Identifiable {
    let item: EpisodeItem
    let id: Int64

    init(_ item: EpisodeItem) {
        self.item = item
        id = item.episode.id
    }
}

private struct EpisodeCard: View {
    let item: EpisodeItem
    let marked: Bool
    let play: () -> Void
    @State private var pointed = false

    var body: some View {
        Button(action: play) {
            VStack(alignment: .leading, spacing: 4) {
                WidePicture(address: item.episode.imageUrl, progress: watched, pointed: pointed, marked: marked)
                Text(item.episode.label).font(.strong)
                Text(item.episode.detail(item.progress) ?? " ").font(.small).foregroundStyle(.softChalk)
            }
            .lineLimit(1)
            .frame(width: WidePicture.width, alignment: .leading)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .onHover { pointed = $0 }
        .help(item.episode.plot ?? item.episode.label)
    }

    private var watched: Float? {
        guard let progress = item.progress, progress.started || progress.finished else { return nil }
        return progress.finished ? 1 : progress.fraction
    }
}

extension Season {
    fileprivate var label: String { String(localized: "Season \(number)") }
}

extension Title {
    /// "2021  ·  ★ 7.4  ·  96 min  ·  4K  ·  Drama".
    func facts(_ details: TitleDetails?) -> String {
        [
            year.map { String($0.intValue) },
            rating.map { "★ " + $0.doubleValue.formatted(.number.precision(.fractionLength(1))) },
            details?.durationSeconds.map { minutes($0.intValue) },
            quality.isEmpty ? nil : quality,
            details?.genre,
        ].compactMap(\.self).joined(separator: "  ·  ")
    }
}

extension PlayTarget {
    /// What the main button does, in as few words as say it.
    fileprivate var label: String {
        switch (episode, resumes) {
        case (nil, nil): String(localized: "Play")
        case (nil, let resumes?): String(localized: "Resume at \(clock(resumes.positionMillis))")
        case (let episode?, nil): String(localized: "Play \(episode.code)")
        case (let episode?, _): String(localized: "Resume \(episode.code)")
        }
    }
}
