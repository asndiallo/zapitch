import SwiftUI
import ZapitchCore

/// A card on Home, by what it's of rather than the item itself, which changes as programmes do.
enum HomeCard: Hashable {
    case unfinished(TitleId)
    case myList(TitleId)
    case recent(String)
    case favorite(String)
    case newest(TitleId)
    /// By the title that was watched, and the one suggested.
    case suggested(because: TitleId, TitleId)
}

/// What the top of Home says about a card.
struct Featured {
    let name: String
    var facts = ""
    var text: String?
    var programme: Programme?
    var watched: ContinueItem?
    /// A movie or a show, whose page has more to say.
    var title: TitleKey?
}

extension HomeUiState {
    /// What's known of [card], or of the first one once it's gone.
    func featured(_ card: HomeCard?) -> Featured? {
        switch card {
        case .unfinished(let id):
            if let item = unfinished.first(where: { TitleId($0.playable.title) == id }) { return Self.about(item) }
        case .myList(let id):
            if let title = myList.first(where: { TitleId($0.key) == id }) { return Self.about(title) }
        case .newest(let id):
            if let title = newest.first(where: { TitleId($0.key) == id }) { return Self.about(title) }
        case .suggested(let because, let id):
            let titles = suggestions.first { TitleId($0.because) == because }?.titles
            if let title = titles?.first(where: { TitleId($0.key) == id }) { return Self.about(title) }
        case .recent(let id):
            if let item = recent.first(where: { $0.station.id == id }) { return Self.about(item) }
        case .favorite(let id):
            if let item = favorites.first(where: { $0.station.id == id }) { return Self.about(item) }
        case nil: break
        }
        return unfinished.first.map(Self.about) ?? myList.first.map(Self.about) ?? recent.first.map(Self.about)
            ?? favorites.first.map(Self.about) ?? newest.first.map(Self.about)
            ?? suggestions.first?.titles.first.map(Self.about)
    }

    private static func about(_ item: ContinueItem) -> Featured {
        Featured(name: item.name, watched: item, title: item.playable.title)
    }

    private static func about(_ title: Title) -> Featured {
        Featured(name: title.name, facts: title.facts(nil), title: title.key)
    }

    /// What's on leads, as that's what someone chooses by.
    private static func about(_ item: StationItem) -> Featured {
        guard let now = item.now else { return Featured(name: item.station.name, facts: item.qualities ?? "") }
        return Featured(
            name: now.title,
            facts: "\(item.station.name)  ·  \(now.hours)",
            text: now.description_, programme: now)
    }
}

/// The card someone is on, larger, over its picture. VoiceOver has read the card, so it skips this.
struct FeaturedCard: View {
    static let height: CGFloat = 190
    let about: Featured
    /// Nil until the title was stopped on, or while it's another's.
    let look: TitleLook?

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(about.name).font(.hero).lineLimit(2)
            let facts = look?.title?.facts(look?.details) ?? about.facts
            if !facts.isEmpty { Text(facts).foregroundStyle(.softChalk).lineLimit(1) }
            if let text = look?.details?.plot ?? about.text, !text.isEmpty {
                Text(text).font(.reading).lineLimit(2)
            }
            if let programme = about.programme { ProgrammeBar(programme: programme).frame(width: 180) }
            if let watched = about.watched {
                HStack(spacing: 12) {
                    FractionBar(done: watched.progress.fraction).frame(width: 180)
                    Text(watched.left).font(.strong)
                }
            }
        }
        .frame(maxWidth: 520, alignment: .leading)
        .frame(maxWidth: .infinity, minHeight: Self.height, maxHeight: Self.height, alignment: .topLeading)
        .accessibilityHidden(true)
    }
}
