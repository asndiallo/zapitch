import SwiftUI
import ZapitchCore

/// A title's key, cheap to compare. Kotlin's would be asked across the bridge for every poster at every key press.
struct TitleId: Hashable {
    let source: Int64
    let isShow: Bool
    let id: Int64

    init(_ key: TitleKey) {
        source = key.source
        isShow = key.kind == .show
        id = key.id
    }
}

struct ListedTitle: Identifiable {
    let id: TitleId
    let title: Title

    /// "2021  ·  4K".
    var summary: String {
        [title.year.map { String($0.intValue) }, title.quality.isEmpty ? nil : title.quality]
            .compactMap(\.self).joined(separator: "  ·  ")
    }
}

/// The titles with their ids, worked out once for each new state.
@MainActor
final class ListedTitles {
    private var state: AnyObject?
    private var titles: [ListedTitle] = []

    func of(_ state: AnyObject, _ read: () -> [Title]) -> [ListedTitle] {
        if state !== self.state {
            self.state = state
            titles = read().map { ListedTitle(id: TitleId($0.key), title: $0) }
        }
        return titles
    }
}

/// A poster, or a film strip while it loads or when there's none.
struct Poster: View {
    let address: String?
    let width: CGFloat

    var body: some View {
        // Its place is the same whatever the picture's shape.
        Color.clear
            .frame(width: width, height: width * 1.5)
            .overlay {
                RemotePicture(address: address, longerSide: width * 1.5) { picture in
                    picture.scaledToFill()
                } missing: {
                    ZStack {
                        Rectangle().fill(.turf)
                        Image(systemName: "film").font(.system(size: width / 5)).foregroundStyle(.softChalk)
                    }
                }
            }
            .clipShape(.rect(cornerRadius: 10))
    }
}

/// A title's poster, name and year, and how far it was watched when that's known.
struct PosterCard: View {
    static let width: CGFloat = 140
    let name: String
    let address: String?
    let detail: String
    var progress: Float?
    let marked: Bool
    let open: () -> Void
    @State private var pointed = false

    var body: some View {
        Button(action: open) {
            VStack(alignment: .leading, spacing: 4) {
                Poster(address: address, width: Self.width)
                    .overlay(alignment: .bottom) {
                        if let progress { FractionBar(done: progress).padding(8) }
                    }
                    .overlay {
                        if pointed { RoundedRectangle(cornerRadius: 10).fill(.chalk.opacity(0.12)) }
                    }
                    .keyboardMark(marked, cornerRadius: 10)
                Text(name).font(.system(size: 13, weight: .semibold))
                Text(detail.isEmpty ? " " : detail).font(.system(size: 12)).foregroundStyle(.softChalk)
            }
            .lineLimit(1)
            .frame(width: Self.width, alignment: .leading)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .onHover { pointed = $0 }
        .help(name)
    }
}

/// Posters in as many columns as fit. A click or Return opens one.
struct PosterGrid: View {
    let titles: [ListedTitle]
    @Binding var chosen: TitleId?
    let hasKeyboard: Bool
    let open: (Title) -> Void

    private static let gap: CGFloat = 16

    var body: some View {
        GeometryReader { space in
            let columns = max(1, Int((space.size.width + Self.gap) / (PosterCard.width + Self.gap)))
            ScrollViewReader { scroll in
                ScrollView {
                    LazyVGrid(
                        columns: Array(
                            repeating: GridItem(
                                .flexible(minimum: PosterCard.width), spacing: Self.gap, alignment: .leading),
                            count: columns),
                        alignment: .leading, spacing: 18
                    ) {
                        ForEach(titles) { listed in
                            PosterCard(
                                name: listed.title.name, address: listed.title.posterUrl, detail: listed.summary,
                                marked: listed.id == chosen && hasKeyboard
                            ) {
                                chosen = listed.id
                                open(listed.title)
                            }
                        }
                    }
                    .padding(3)
                    .padding(.bottom, 17)
                }
                .arrowKeys(through: titles.map(\.id), from: chosen, across: 1, down: columns) { id in
                    chosen = id
                    scroll.scrollTo(id)
                }
                .onKeyPress(.return) {
                    guard let title = titles.first(where: { $0.id == chosen })?.title else { return .ignored }
                    open(title)
                    return .handled
                }
                .onAppear {
                    if let chosen { scroll.scrollTo(chosen, anchor: .center) }
                }
            }
        }
    }
}

/// A titled row of cards that scrolls sideways, with the keyboard's help.
struct CardRow<Item: Identifiable, Card: View>: View {
    let heading: LocalizedStringKey?
    let items: [Item]
    @Binding var chosen: Item.ID?
    let leave: (_ down: Bool) -> Void
    let open: (Item) -> Void
    @ViewBuilder let card: (Item) -> Card

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            if let heading { Text(heading).font(.title3.weight(.semibold)).foregroundStyle(.softChalk) }
            ScrollViewReader { scroll in
                ScrollView(.horizontal) {
                    LazyHStack(alignment: .top, spacing: 16) {
                        ForEach(items) { card($0) }
                    }
                    .padding(3)
                }
                .arrowKeys(through: items.map(\.id), from: chosen, across: 1, leave: leave) { id in
                    chosen = id
                    scroll.scrollTo(id)
                }
                .onKeyPress(.return) {
                    guard let item = items.first(where: { $0.id == chosen }) else { return .ignored }
                    open(item)
                    return .handled
                }
                .onAppear {
                    if let chosen { scroll.scrollTo(chosen, anchor: .center) }
                }
            }
        }
    }
}
