import SwiftUI
import ZapitchCore

/// The title pages open in a place, one over the other. Kept while a title plays, so leaving the player comes back to
/// the page as it was.
@MainActor
class TitlePath: ObservableObject {
    @Published var pages: [TitleKey] = [] {
        didSet { visits = visits.filter { pages.contains($0.key) } }
    }
    private var visits: [TitleKey: TitleVisit] = [:]
    let container: AppleContainer
    private(set) var profile: Profile

    init(container: AppleContainer, profile: Profile) {
        self.container = container
        self.profile = profile
    }

    /// Another device can change the profile's sources while this is open.
    func follow(_ profile: Profile) {
        self.profile = profile
        pages.removeAll { !profile.has(source: $0.source) }
    }

    func open(_ key: TitleKey) { pages.append(key) }

    func visit(_ key: TitleKey) -> TitleVisit {
        if let visit = visits[key] { return visit }
        let visit = TitleVisit(container.title(profile: profile, key: key))
        // A page on its way out is drawn a last time, after it has left the path.
        if pages.contains(key) { visits[key] = visit }
        return visit
    }
}

/// One title's page, and where the keyboard was on it.
@MainActor
final class TitleVisit: ObservableObject {
    enum Area { case actions, seasons, episodes, similar }

    private let held: Held<TitleViewModel>
    @Published var area = Area.actions
    @Published var action = TitleAction.play
    @Published var episode: Int64?
    @Published var similar: TitleId?
    let listedSimilar = ListedTitles()

    init(_ screen: Screen<TitleViewModel>) { held = Held(screen) }

    var model: TitleViewModel { held.model }
}

enum TitleAction: Hashable { case play, startOver, retry, myList, forget }

/// Movies, or shows: where someone is among them.
@MainActor
final class TitlePlace: TitlePath, Searchable {
    let kind: TitleKind
    @Published var chosen: TitleId?
    @Published var found: TitleId?
    @Published var search = SearchField()
    @Published var scope = TitleSearchScope.category
    /// Made when the place is first opened, since it asks the provider for its categories.
    var browser: Held<TitleBrowserViewModel> {
        if let opened { return opened }
        let browser = Held(container.titles(profile: profile, kind: kind))
        opened = browser
        return browser
    }
    private var opened: Held<TitleBrowserViewModel>?

    init(container: AppleContainer, profile: Profile, kind: TitleKind) {
        self.kind = kind
        super.init(container: container, profile: profile)
    }

    override func follow(_ profile: Profile) {
        objectWillChange.send()
        // Its categories are those of the sources it was made for.
        opened = nil
        super.follow(profile)
    }
}

/// [root], with the title pages opened from it on top.
struct TitleStack<Root: View>: View {
    @ObservedObject var path: TitlePath
    let play: (Watching) -> Void
    @ViewBuilder let root: Root

    var body: some View {
        NavigationStack(path: $path.pages) {
            root.navigationDestination(for: TitleKey.self) { key in
                TitlePageView(
                    visit: path.visit(key), play: play, open: path.open,
                    back: { if !path.pages.isEmpty { path.pages.removeLast() } })
            }
        }
    }
}
