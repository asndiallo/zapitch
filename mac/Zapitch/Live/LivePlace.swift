import SwiftUI
import ZapitchCore

/// Where someone is in Live TV, kept while a channel plays.
@MainActor
final class LivePlace: ObservableObject, Searchable {
    /// Made when the place is first opened, since it reads the channels.
    private(set) lazy var browser = Held(container.liveTv(profile: profile))
    /// Made on the first search.
    private(set) lazy var finder = Held(container.channelSearch(profile: profile))
    /// The channel the arrow keys are on, in its category and among those found.
    @Published var chosen: String?
    @Published var found: String?
    @Published var search = SearchField()
    private let container: AppleContainer
    private let profile: Profile

    init(container: AppleContainer, profile: Profile) {
        self.container = container
        self.profile = profile
    }
}
