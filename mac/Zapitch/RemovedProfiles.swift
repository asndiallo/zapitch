import Combine
import SwiftUI
import ZapitchCore

/// The profiles that can still be brought back. The menu watches them itself and only says which was asked for: a submenu
/// keeps what a window told it first, which can be about a profile that's no longer the one watching.
@MainActor
final class RemovedProfiles: ObservableObject {
    @Published private(set) var choices: [RemovedChoice] = []
    /// For the window, which knows whose PIN it takes.
    let asked = PassthroughSubject<RemovedChoice, Never>()
    private let screen: Held<RemovedProfilesViewModel>
    private var watching: Task<Void, Never>?

    init(_ container: AppleContainer) {
        let screen = Held(container.removedProfiles())
        self.screen = screen
        watching = Task { [weak self] in
            for await choices in screen.model.choices { self?.choices = choices }
        }
    }

    func bringBack(_ choice: RemovedChoice) {
        screen.model.bringBack(id: choice.id)
    }
}
